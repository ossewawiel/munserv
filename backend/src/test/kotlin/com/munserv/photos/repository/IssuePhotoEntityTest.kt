package com.munserv.photos.repository

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

/**
 * Unit tests for IssuePhotoEntity JPA entity.
 */
class IssuePhotoEntityTest {
    private val testPhotoUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val testIssueUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val testCreatedAt = Instant.parse("2026-01-15T10:30:00Z")

    private fun createTestEntity() =
        IssuePhotoEntity(
            id = testPhotoUuid,
            issueId = testIssueUuid,
            fileName = "photo.jpg",
            thumbnailFileName = "photo-thumb.jpg",
            sortOrder = 1,
            createdAt = testCreatedAt,
        )

    @Nested
    inner class ToDomain {
        @Test
        fun `should convert entity to domain correctly`() {
            val entity = createTestEntity()
            val domain = entity.toDomain()

            domain.id.value shouldBe testPhotoUuid
            domain.issueId.value shouldBe testIssueUuid
            domain.fileName shouldBe "photo.jpg"
            domain.thumbnailFileName shouldBe "photo-thumb.jpg"
            domain.sortOrder shouldBe 1
            domain.createdAt shouldBe testCreatedAt
        }
    }
}
