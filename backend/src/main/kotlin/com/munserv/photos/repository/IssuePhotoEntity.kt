package com.munserv.photos.repository

import com.munserv.issues.domain.IssueId
import com.munserv.photos.domain.IssuePhoto
import com.munserv.photos.domain.PhotoFacts
import com.munserv.photos.domain.PhotoId
import com.munserv.shared.types.GeoPoint
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.locationtech.jts.geom.Point
import java.time.Instant
import java.util.UUID

/**
 * JPA Entity for issue_photos table.
 * Reads database rows into the domain model.
 */
@Entity
@Table(name = "issue_photos")
class IssuePhotoEntity(
    @Id
    val id: UUID,
    @Column(name = "issue_id", nullable = false)
    val issueId: UUID,
    @Column(name = "file_name", nullable = false)
    val fileName: String,
    @Column(name = "thumbnail_file_name", nullable = false)
    val thumbnailFileName: String,
    @Column(name = "sort_order", nullable = false)
    val sortOrder: Int,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant,
    @Column(name = "taken_at")
    val takenAt: Instant? = null,
    @Column(name = "taken_location", columnDefinition = "geography(Point,4326)")
    val takenLocation: Point? = null,
    @Column(name = "submitted_at", nullable = false)
    val submittedAt: Instant = createdAt,
) {
    /**
     * Convert JPA entity to domain model.
     */
    fun toDomain(): IssuePhoto =
        IssuePhoto(
            id = PhotoId(id),
            issueId = IssueId(issueId),
            fileName = fileName,
            thumbnailFileName = thumbnailFileName,
            sortOrder = sortOrder,
            createdAt = createdAt,
            submittedAt = submittedAt,
            facts =
                PhotoFacts(
                    takenAt = takenAt,
                    takenLocation = takenLocation?.let { GeoPoint(latitude = it.y, longitude = it.x) },
                ),
        )
}
