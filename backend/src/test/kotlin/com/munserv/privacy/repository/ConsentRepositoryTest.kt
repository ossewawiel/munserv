package com.munserv.privacy.repository

import com.munserv.TestContainersConfig
import com.munserv.privacy.domain.Consent
import com.munserv.privacy.domain.ConsentId
import com.munserv.privacy.domain.NoticeLanguage
import com.munserv.privacy.domain.NoticeVersion
import com.munserv.shared.types.MemberId
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.util.UUID

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestContainersConfig::class, JpaConsentRepository::class)
class ConsentRepositoryTest {
    @Autowired
    private lateinit var repository: ConsentRepository

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Test
    fun `should find the saved consent of the member`() {
        val memberId = insertMember()
        val consent =
            Consent(
                id = ConsentId.generate(),
                memberId = memberId,
                noticeVersion = requireNotNull(NoticeVersion.parse("placeholder-1")),
                noticeLanguage = NoticeLanguage.AF,
                acceptedAt = Instant.parse("2026-01-05T10:00:00Z"),
            )

        repository.save(consent)

        repository.findByMemberId(memberId) shouldContainExactly listOf(consent)
    }

    @Test
    fun `should find nothing when the member has no consent`() {
        repository.findByMemberId(insertMember()).shouldBeEmpty()
    }

    @Test
    fun `should keep the first consent when the same version is saved again`() {
        val memberId = insertMember()
        val first = consent(memberId, "placeholder-1")

        repository.saveIfAbsent(first) shouldBe true
        repository.saveIfAbsent(consent(memberId, "placeholder-1")) shouldBe false

        repository.findByMemberId(memberId) shouldContainExactly listOf(first)
    }

    @Test
    fun `should say a consent exists only for the accepted version`() {
        val memberId = insertMember()
        repository.saveIfAbsent(consent(memberId, "1"))

        repository.existsFor(memberId, version("1")) shouldBe true
        repository.existsFor(memberId, version("2")) shouldBe false
    }

    private fun version(raw: String) = requireNotNull(NoticeVersion.parse(raw))

    private fun consent(
        memberId: MemberId,
        raw: String,
    ) = Consent(
        id = ConsentId.generate(),
        memberId = memberId,
        noticeVersion = version(raw),
        noticeLanguage = NoticeLanguage.EN,
        acceptedAt = Instant.parse("2026-01-05T10:00:00Z"),
    )

    private fun insertMember(): MemberId {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO members (id, sector_id, email, email_hash, first_name, surname, address, registration_location)
            VALUES (?, '550e8400-e29b-41d4-a716-446655440001', ?, ?, 'Consent', 'Check', '1 Test Street',
                    ST_GeogFromText('POINT(27.98 -26.13)'))
            """.trimIndent(),
            id,
            "$id@example.com",
            id.toString(),
        )
        return MemberId(id)
    }
}
