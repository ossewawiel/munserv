package com.munserv.issues.domain

import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.support.domain.SupportGrantId
import java.time.Instant

/**
 * Domain model representing a state change entry in an issue's history.
 * Each state transition is recorded for audit trail purposes.
 * At most one actor is set: an admin, a ground admin or a support grant.
 */
data class IssueStateHistoryEntry(
    val id: IssueStateHistoryId,
    val issueId: IssueId,
    val state: IssueState,
    val changedAt: Instant,
    val changedBy: AdminId?,
    val note: String?,
    val changedByMember: MemberId? = null,
    val changedByGrant: SupportGrantId? = null,
)
