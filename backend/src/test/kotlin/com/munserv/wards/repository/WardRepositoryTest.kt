package com.munserv.wards.repository

import com.munserv.TestContainersConfig
import com.munserv.shared.types.PodId
import com.munserv.shared.types.WardId
import com.munserv.wards.domain.Ward
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles

@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
class WardRepositoryTest {
    @Autowired
    private lateinit var wardRepository: WardRepository

    // Default pod from V003, seed ward from V030
    private val defaultPodId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val seedWardId = WardId.fromString("550e8400-e29b-41d4-a716-446655440030")

    @Test
    fun `should return seeded ward when pod has wards`() {
        val wards = wardRepository.findByPodId(defaultPodId)

        wards shouldContainExactly listOf(Ward(id = seedWardId, podId = defaultPodId, name = "Test Ward North"))
    }

    @Test
    fun `should return empty list when pod has no wards`() {
        val wards = wardRepository.findByPodId(PodId.generate())

        wards.shouldBeEmpty()
    }
}
