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
import org.locationtech.jts.geom.Coordinate
import org.locationtech.jts.geom.GeometryFactory
import org.locationtech.jts.geom.Point
import org.locationtech.jts.geom.PrecisionModel
import java.time.Instant
import java.util.UUID

/**
 * JPA Entity for issue_photos table.
 * Converts between database representation and domain model.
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
            facts =
                PhotoFacts(
                    takenAt = takenAt,
                    takenLocation = takenLocation?.let { GeoPoint(latitude = it.y, longitude = it.x) },
                ),
        )

    companion object {
        private val geometryFactory = GeometryFactory(PrecisionModel(), 4326)

        /**
         * Convert domain model to JPA entity.
         */
        fun fromDomain(photo: IssuePhoto): IssuePhotoEntity =
            IssuePhotoEntity(
                id = photo.id.value,
                issueId = photo.issueId.value,
                fileName = photo.fileName,
                thumbnailFileName = photo.thumbnailFileName,
                sortOrder = photo.sortOrder,
                createdAt = photo.createdAt,
                takenAt = photo.facts.takenAt,
                takenLocation =
                    photo.facts.takenLocation?.let {
                        geometryFactory.createPoint(Coordinate(it.longitude, it.latitude))
                    },
            )
    }
}
