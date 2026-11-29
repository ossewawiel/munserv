package com.munserv.wards.service

import com.munserv.shared.types.PodId
import com.munserv.shared.types.WardId
import com.munserv.wards.domain.Ward
import com.munserv.wards.repository.WardRepository
import io.kotest.matchers.shouldBe
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class WardServiceTest {
    private val wardRepository: WardRepository = mockk()
    private lateinit var service: WardService

    private val podId = PodId.generate()

    @BeforeEach
    fun setUp() {
        clearAllMocks()
        service = WardService(wardRepository)
    }

    @Test
    fun `should return repository wards when pod is given`() {
        val wards =
            listOf(
                Ward(id = WardId.generate(), podId = podId, name = "East"),
                Ward(id = WardId.generate(), podId = podId, name = "West"),
            )
        every { wardRepository.findByPodId(podId) } returns wards

        val result = service.listForPod(podId)

        result shouldBe wards
        verify(exactly = 1) { wardRepository.findByPodId(podId) }
    }
}
