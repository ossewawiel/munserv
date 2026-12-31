package com.munserv.photos.domain

import com.munserv.issues.domain.IssueId
import java.time.Instant

/**
 * Domain entity representing a photo attached to an issue.
 * Immutable - use copy() for updates.
 */
data class IssuePhoto(
    val id: PhotoId,
    val issueId: IssueId,
    val fileName: String,
    val thumbnailFileName: String,
    val sortOrder: Int,
    val createdAt: Instant,
    val facts: PhotoFacts = PhotoFacts.NONE,
    /** When the member submitted the photo in the app. The photo check counts from it. */
    val submittedAt: Instant = createdAt,
)
