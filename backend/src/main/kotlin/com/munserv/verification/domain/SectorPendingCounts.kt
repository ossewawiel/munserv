package com.munserv.verification.domain

import com.munserv.shared.types.MemberId

/**
 * Pending verification counts for one sector: those nobody is assigned to, and those per assignee.
 * A ground admin's pending count is the unassigned ones plus the ones assigned to them.
 */
data class SectorPendingCounts(
    val unassigned: Long,
    val byAssignee: Map<MemberId, Long>,
) {
    fun forGroundAdmin(memberId: MemberId): Long = unassigned + (byAssignee[memberId] ?: 0)

    companion object {
        val NONE = SectorPendingCounts(0, emptyMap())
    }
}
