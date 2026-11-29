package com.munserv.verification.domain

import com.munserv.shared.types.MemberId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SectorPendingCountsTest {
    private val sipho = MemberId.generate()
    private val thandi = MemberId.generate()

    @Test
    fun `should add unassigned to assigned when member has assigned verifications`() {
        val counts = SectorPendingCounts(unassigned = 2, byAssignee = mapOf(sipho to 3L))

        counts.forGroundAdmin(sipho) shouldBe 5L
    }

    @Test
    fun `should return unassigned only when member has none assigned`() {
        val counts = SectorPendingCounts(unassigned = 2, byAssignee = mapOf(sipho to 3L))

        counts.forGroundAdmin(thandi) shouldBe 2L
    }
}
