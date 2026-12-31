package com.munserv.photos.repository

import com.munserv.issues.domain.IssueId
import com.munserv.photos.domain.IssuePhoto
import com.munserv.photos.domain.PhotoId
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Repository
import java.time.Instant
import java.util.UUID

/**
 * Spring Data JPA repository for IssuePhotoEntity.
 */
interface SpringDataIssuePhotoRepository : JpaRepository<IssuePhotoEntity, UUID> {
    @Query("SELECT p FROM IssuePhotoEntity p WHERE p.issueId = :issueId ORDER BY p.sortOrder ASC")
    fun findByIssueIdOrderBySortOrder(issueId: UUID): List<IssuePhotoEntity>

    @Query("SELECT COALESCE(MAX(p.sortOrder), -1) + 1 FROM IssuePhotoEntity p WHERE p.issueId = :issueId")
    fun findNextSortOrder(issueId: UUID): Int

    fun deleteByIssueId(issueId: UUID)

    /** ST_MakePoint gives null for a photo without a place, so its location stays null. */
    @Modifying
    @Query(
        value = """
            INSERT INTO issue_photos
                (id, issue_id, file_name, thumbnail_file_name, sort_order, created_at, submitted_at,
                 taken_at, taken_location)
            VALUES
                (:id, :issueId, :fileName, :thumbnailFileName, :sortOrder, :createdAt, :submittedAt,
                 CAST(:takenAt AS timestamptz),
                 CAST(ST_SetSRID(ST_MakePoint(
                     CAST(:longitude AS double precision), CAST(:latitude AS double precision)), 4326) AS geography))
            ON CONFLICT (id) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        id: UUID,
        issueId: UUID,
        fileName: String,
        thumbnailFileName: String,
        sortOrder: Int,
        createdAt: Instant,
        submittedAt: Instant,
        takenAt: Instant?,
        longitude: Double?,
        latitude: Double?,
    ): Int
}

/**
 * Implementation of IssuePhotoRepository using Spring Data JPA.
 * Converts between domain and JPA entities.
 */
@Repository
class JpaIssuePhotoRepository(
    private val jpa: SpringDataIssuePhotoRepository,
) : IssuePhotoRepository {
    override fun findById(id: PhotoId): IssuePhoto? = jpa.findByIdOrNull(id.value)?.toDomain()

    override fun findByIssueId(issueId: IssueId): List<IssuePhoto> = jpa.findByIssueIdOrderBySortOrder(issueId.value).map { it.toDomain() }

    override fun insertIfAbsent(photo: IssuePhoto): Boolean =
        jpa.insertIfAbsent(
            id = photo.id.value,
            issueId = photo.issueId.value,
            fileName = photo.fileName,
            thumbnailFileName = photo.thumbnailFileName,
            sortOrder = photo.sortOrder,
            createdAt = photo.createdAt,
            submittedAt = photo.submittedAt,
            takenAt = photo.facts.takenAt,
            longitude = photo.facts.takenLocation?.longitude,
            latitude = photo.facts.takenLocation?.latitude,
        ) == 1

    override fun deleteById(id: PhotoId) {
        jpa.deleteById(id.value)
    }

    override fun deleteByIssueId(issueId: IssueId) {
        jpa.deleteByIssueId(issueId.value)
    }

    override fun getNextSortOrder(issueId: IssueId): Int = jpa.findNextSortOrder(issueId.value)
}
