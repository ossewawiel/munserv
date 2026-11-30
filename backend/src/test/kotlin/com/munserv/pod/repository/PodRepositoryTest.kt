package com.munserv.pod.repository

import com.munserv.TestContainersConfig
import com.munserv.pod.domain.Pod
import com.munserv.shared.types.PodId
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataAccessException
import org.springframework.test.context.ActiveProfiles
import java.time.Instant

@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
class PodRepositoryTest {
    @Autowired
    private lateinit var podRepository: PodRepository

    // Default pod from V003
    private val seedPodId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")

    @Test
    fun `should return the seed pod when findCurrent is called`() {
        val pod = podRepository.findCurrent()

        pod?.id shouldBe seedPodId
    }

    @Test
    fun `should refuse a second pod when one pod exists`() {
        val now = Instant.parse("2026-11-30T00:00:00Z")
        val second =
            Pod(
                id = PodId.generate(),
                name = "Second",
                displayName = Pod.displayNameFor("Second"),
                logoUrl = null,
                config = emptyMap(),
                setupCompletedAt = null,
                createdAt = now,
                updatedAt = now,
            )

        val error = shouldThrow<DataAccessException> { podRepository.save(second) }

        (error.mostSpecificCause.message ?: "") shouldContain "uq_pods_single_pod"
        podRepository.findCurrent()?.id shouldBe seedPodId
    }
}
