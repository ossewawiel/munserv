package com.munserv.ai.service

import com.munserv.TestContainersConfig
import com.munserv.ai.FakeClaude
import com.munserv.ai.FakeResponse
import com.munserv.ai.config.AiProperties
import com.munserv.ai.domain.AiAdvisor
import com.munserv.ai.domain.AiHelper
import com.munserv.ai.domain.AiKeyState
import com.munserv.ai.domain.AiKeyTestResult
import com.munserv.ai.domain.AiOffReason
import com.munserv.ai.domain.AiQuestion
import com.munserv.ai.repository.AiAccountRepository
import com.munserv.ai.repository.AiCallRepository
import com.munserv.pod.service.PodService
import com.munserv.privacy.config.PrivacyNoticeProperties
import com.munserv.privacy.service.PrivacyNoticeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.PodId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.core.io.DefaultResourceLoader
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.context.TestPropertySource
import org.springframework.transaction.PlatformTransactionManager
import java.nio.file.Path
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.writeText

private val POD = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")
private val POD_CHIEF = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")
private const val MODEL = "claude-haiku-5-5"
private const val KEY = "sk-ant-test-0000000000000000wXyZ"

@SpringBootTest
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@TestPropertySource(properties = ["munserv.ai.key-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="])
class AiCallsTest {
    @Autowired
    private lateinit var accounts: AiAccountRepository

    @Autowired
    private lateinit var ledger: AiCallRepository

    @Autowired
    private lateinit var cipher: KeyCipher

    @Autowired
    private lateinit var advisor: AiAdvisor

    @Autowired
    private lateinit var properties: AiProperties

    @Autowired
    private lateinit var podService: PodService

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var accountService: AiAccountService

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val noon = Instant.parse("2026-03-10T10:00:00Z")

    private val question =
        AiQuestion(
            model = MODEL,
            instructions = "Answer.",
            pictures = emptyList(),
            text = "Is this a pothole?",
            answerSchema = mapOf("type" to "object"),
            maxAnswerTokens = 300,
            timeout = Duration.ofSeconds(20),
        )

    private val price get() = AiPrice(requireNotNull(properties.models[MODEL]))

    @BeforeEach
    fun setUp() {
        cleanUp()
        fake.reset()
        saveKey()
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM ai_calls")
        jdbc.update("DELETE FROM ai_accounts")
        jdbc.update("DELETE FROM audit_logs WHERE action::text LIKE 'AI\\_%'")
    }

    private fun saveKey() {
        accountService.saveKey(POD_CHIEF, KEY).shouldBeInstanceOf<AiAccountResult.Success>()
    }

    private fun notices(folder: String = "classpath:/privacy-notice/") =
        PrivacyNoticeService(PrivacyNoticeProperties(folder), DefaultResourceLoader())

    private fun stateReader(
        at: Instant = noon,
        invented: Boolean = true,
        notices: PrivacyNoticeService = notices(),
    ) = AiHelpersStateReader(
        accounts,
        ledger,
        cipher,
        notices,
        properties.copy(inventedDataOnly = invented),
        podService,
        Clock.fixed(at, ZoneOffset.UTC),
    )

    private fun calls(
        at: Instant = noon,
        invented: Boolean = true,
        notices: PrivacyNoticeService = notices(),
    ) = AiCalls(
        accounts,
        ledger,
        stateReader(at, invented, notices),
        cipher,
        advisor,
        properties,
        podService,
        transactionManager,
        Clock.fixed(at, ZoneOffset.UTC),
    )

    private fun ask(calls: AiCalls = calls()) = calls.ask(AiHelper.PHOTO_CHECK, question)

    private fun keyState() = stateReader().keyState(accounts.find(POD))

    private fun setLimit(nanoUsd: Long) {
        jdbc.update("UPDATE ai_accounts SET daily_limit_nano_usd = ?", nanoUsd)
    }

    private fun costs(): List<Long?> =
        jdbc.queryForList("SELECT cost_nano_usd FROM ai_calls ORDER BY created_at", Long::class.javaObjectType)

    @Test
    fun `should send no more calls than the limit has room for when fifty come at once`() {
        setLimit(7 * price.highestCostNanoUsd(question))
        // Slow enough that no call is settled before the last one asks for room
        fake.answerWith(FakeResponse(delay = Duration.ofSeconds(5)))
        val calls = calls()
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(50)

        val pending =
            (1..50).map {
                pool.submit<AiOutcome> {
                    start.await()
                    ask(calls)
                }
            }
        start.countDown()
        val outcomes = pending.map { it.get(60, TimeUnit.SECONDS) }
        pool.shutdown()

        fake.requests shouldHaveSize 7
        outcomes.count { it is AiOutcome.Answer } shouldBe 7
        outcomes.count { it == AiOutcome.NotAsked(AiOffReason.LIMIT_REACHED) } shouldBe 43
    }

    @Test
    fun `should replace the amount set aside with the real cost, or keep or give back all of it`() {
        ask() shouldBe AiOutcome.Answer("""{"looks_right":true}""", MODEL)
        fake.answerWith(FakeResponse(stopReason = "max_tokens"))
        ask() shouldBe AiOutcome.NoAnswer
        fake.answerWith(FakeResponse(status = 500))
        ask() shouldBe AiOutcome.TryLater
        listOf(400, 402, 429, 529).forEach {
            fake.answerWith(FakeResponse(status = it))
            ask() shouldBe AiOutcome.TryLater
        }

        // 1200 * 100 + 34 * 500; a server error may have cost something, so it has no cost and keeps its amount
        costs() shouldBe listOf(137_000L, 137_000L, null, 0L, 0L, 0L, 0L)
        stateReader().spentTodayNanoUsd(POD) shouldBe 2 * 137_000L + price.highestCostNanoUsd(question)
    }

    @Test
    fun `should begin a day at midnight in the time zone of the pod`() {
        // 23:59 and 00:01 in Africa/Johannesburg, which is two hours ahead of UTC
        val before = Instant.parse("2026-03-10T21:59:00Z")
        val after = Instant.parse("2026-03-10T22:01:00Z")
        setLimit(price.highestCostNanoUsd(question))

        ask(calls(at = before))
        ask(calls(at = after)).shouldBeInstanceOf<AiOutcome.Answer>()

        jdbc.queryForList("SELECT day::text FROM ai_calls ORDER BY day", String::class.java) shouldBe
            listOf("2026-03-10", "2026-03-11")
        stateReader(at = before).spentTodayNanoUsd(POD) shouldBe 137_000L
        stateReader(at = after).spentTodayNanoUsd(POD) shouldBe 137_000L
    }

    private fun refusedWith(
        reason: AiOffReason,
        calls: AiCalls = calls(),
        reader: AiHelpersStateReader = stateReader(),
    ) {
        ask(calls) shouldBe AiOutcome.NotAsked(reason)
        reader.stateOf(POD).reason shouldBe reason
        fake.requests.shouldBeEmpty()
    }

    @Test
    fun `should send nothing and say why without a key that can be read`() {
        jdbc.update("UPDATE ai_accounts SET key_ciphertext = set_byte(key_ciphertext, 0, get_byte(key_ciphertext, 0) # 1)")
        refusedWith(AiOffReason.KEY_UNREADABLE)

        jdbc.update("DELETE FROM ai_accounts")
        refusedWith(AiOffReason.NO_KEY)
    }

    @Test
    fun `should send nothing until the privacy notice names Anthropic in every language`(
        @TempDir folder: Path,
    ) {
        fun notice(languagesThatName: Set<String>): PrivacyNoticeService {
            folder.resolve("version.txt").writeText("1")
            listOf("en", "af", "zu").forEach {
                val name = if (it in languagesThatName) "Anthropic" else "A company"
                folder.resolve("$it.txt").writeText("# Notice\n## Who\n$name reads photos.\n")
            }
            return notices("file:$folder/")
        }

        val partly = notice(setOf("en", "af"))
        refusedWith(AiOffReason.PRIVACY_NOTICE, calls(invented = false, notices = partly), stateReader(invented = false, notices = partly))
        // The notice comes before a refused key, and invented data takes its place
        jdbc.update("UPDATE ai_accounts SET key_refused_at = now()")
        stateReader(invented = false, notices = partly).stateOf(POD) shouldBe AiHelpersState.Off(AiOffReason.PRIVACY_NOTICE)
        stateReader(notices = partly).stateOf(POD) shouldBe AiHelpersState.Paused(AiOffReason.KEY_REFUSED)

        jdbc.update("UPDATE ai_accounts SET key_refused_at = NULL")
        val full = notice(setOf("en", "af", "zu"))
        stateReader(invented = false, notices = full).stateOf(POD) shouldBe AiHelpersState.On
        ask(calls(invented = false, notices = full)).shouldBeInstanceOf<AiOutcome.Answer>()
    }

    @Test
    fun `should send nothing and say limit_reached once today's spend is at the limit`() {
        ask()
        setLimit(137_000)
        fake.reset()

        refusedWith(AiOffReason.LIMIT_REACHED)
        calls().testKey(POD) shouldBe AiKeyTestResult.LIMIT_REACHED
        fake.requests.shouldBeEmpty()
    }

    @Test
    fun `should say limit_reached while a call does not fit, though the spend is below the limit`() {
        val highest = price.highestCostNanoUsd(question)
        val nextDay = noon.plus(Duration.ofDays(1))
        // Room for the first call, and after it no longer for a second
        setLimit(highest)
        ask().shouldBeInstanceOf<AiOutcome.Answer>()
        stateReader().stateOf(POD) shouldBe AiHelpersState.On

        ask() shouldBe AiOutcome.NotAsked(AiOffReason.LIMIT_REACHED)

        stateReader().spentTodayNanoUsd(POD) shouldBe 137_000L
        stateReader().stateOf(POD) shouldBe AiHelpersState.Paused(AiOffReason.LIMIT_REACHED)
        stateReader(at = nextDay).stateOf(POD) shouldBe AiHelpersState.On
        setLimit(highest + 137_000)
        stateReader().stateOf(POD) shouldBe AiHelpersState.On
        ask().shouldBeInstanceOf<AiOutcome.Answer>()
        fake.requests shouldHaveSize 2
    }

    @Test
    fun `should leave the helpers on when only a test of the key does not fit`() {
        setLimit(1)

        calls().testKey(POD) shouldBe AiKeyTestResult.LIMIT_REACHED

        stateReader().stateOf(POD) shouldBe AiHelpersState.On
        fake.requests.shouldBeEmpty()
    }

    @Test
    fun `should say what a test of the key found and write an audit row for each`() {
        val cases =
            mapOf(
                FakeResponse() to "works",
                FakeResponse(stopReason = "max_tokens") to "works",
                FakeResponse(answer = "") to "works",
                FakeResponse(status = 401) to "refused",
                FakeResponse(status = 402) to "no_credit",
                FakeResponse(status = 529) to "unreachable",
                FakeResponse(status = 500) to "unreachable",
            )

        cases.forEach { (response, expected) ->
            fake.answerWith(response)
            val result = accountService.testKey(POD_CHIEF).shouldBeInstanceOf<AiAccountResult.Tested>()
            result.result.wireValue shouldBe expected
        }
        jdbc.update("DELETE FROM ai_accounts")
        accountService.testKey(POD_CHIEF) shouldBe AiAccountResult.Tested(AiKeyTestResult.NO_KEY)

        jdbc.queryForList(
            "SELECT details->>'result' FROM audit_logs WHERE action = 'AI_KEY_TESTED' AND actor_type = 'POD_CHIEF' " +
                "ORDER BY created_at",
            String::class.java,
        ) shouldBe cases.values.toList() + "no_key"
    }

    @Test
    fun `should ask no more after a refused key until a test works or a key is saved`() {
        fake.answerWith(FakeResponse(status = 401))
        ask() shouldBe AiOutcome.NotAsked(AiOffReason.KEY_REFUSED)
        costs() shouldBe listOf(0L)
        stateReader().stateOf(POD) shouldBe AiHelpersState.Paused(AiOffReason.KEY_REFUSED)
        keyState() shouldBe AiKeyState.REFUSED
        fake.reset()
        refusedWith(AiOffReason.KEY_REFUSED)

        // The test goes out all the same, also when the notice does not name Anthropic
        fake.answerWith(FakeResponse(status = 401))
        calls(invented = false).testKey(POD) shouldBe AiKeyTestResult.REFUSED
        stateReader().stateOf(POD) shouldBe AiHelpersState.Paused(AiOffReason.KEY_REFUSED)
        fake.answerWith(FakeResponse())
        calls(invented = false).testKey(POD) shouldBe AiKeyTestResult.WORKS
        stateReader().stateOf(POD) shouldBe AiHelpersState.On
        keyState() shouldBe AiKeyState.READY

        fake.answerWith(FakeResponse(status = 403))
        ask()
        saveKey()
        stateReader().stateOf(POD) shouldBe AiHelpersState.On
    }

    companion object {
        private val fake = FakeClaude()

        @JvmStatic
        @DynamicPropertySource
        fun fakeService(registry: DynamicPropertyRegistry) {
            registry.add("munserv.ai.base-url") { fake.baseUrl }
        }

        @JvmStatic
        @AfterAll
        fun stop() = fake.close()
    }
}
