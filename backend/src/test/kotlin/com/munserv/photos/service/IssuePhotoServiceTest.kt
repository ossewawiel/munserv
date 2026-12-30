package com.munserv.photos.service

import com.munserv.issues.domain.Issue
import com.munserv.issues.domain.IssueId
import com.munserv.issues.domain.IssueState
import com.munserv.issues.domain.IssueType
import com.munserv.issues.service.IssueResult
import com.munserv.issues.service.IssueService
import com.munserv.photos.domain.IssuePhoto
import com.munserv.photos.domain.PhotoId
import com.munserv.photos.repository.IssuePhotoRepository
import com.munserv.shared.config.PublicAddressProperties
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import com.munserv.verification.service.VerificationService
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.transaction.support.TransactionOperations
import org.springframework.web.multipart.MultipartFile
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class IssuePhotoServiceTest {
    private val repository: IssuePhotoRepository = mockk(relaxed = true)
    private val storageService: PhotoStorageService = mockk(relaxed = true)
    private val validationService: PhotoValidationService = mockk(relaxed = true)
    private val issueService: IssueService = mockk()
    private val verificationService: VerificationService = mockk()
    private val sectorScopeService: SectorScopeService = mockk()
    private val adminActor: AdminActor = AdminActor.Administrator(AdminId.generate())
    private val admin = PhotoActor.Admin(adminActor)
    private val file: MultipartFile = mockk(relaxed = true)
    private val clock: Clock = Clock.fixed(Instant.parse("2026-01-15T10:30:00Z"), ZoneOffset.UTC)

    private val reporterId = MemberId.generate()
    private val otherId = MemberId.generate()
    private val gaId = MemberId.generate()
    private val issueId = IssueId.generate()
    private val photoId = PhotoId.generate()

    private val issue =
        Issue(
            id = issueId,
            sectorId = SectorId.generate(),
            reporterId = reporterId,
            type = IssueType.POTHOLE,
            state = IssueState.Reported,
            location = GeoPoint(-26.0, 28.0),
            address = null,
            description = null,
            heat = 10,
            reportCount = 1,
            createdAt = Instant.now(),
            updatedAt = Instant.now(),
        )
    private val photo =
        IssuePhoto(
            id = photoId,
            issueId = issueId,
            fileName = "u.jpg",
            thumbnailFileName = "t.jpg",
            sortOrder = 0,
            createdAt = Instant.now(),
        )

    private lateinit var service: IssuePhotoService

    @BeforeEach
    fun setUp() {
        service =
            IssuePhotoService(
                repository,
                storageService,
                validationService,
                issueService,
                verificationService,
                sectorScopeService,
                PhotoFactsReader(ZoneOffset.UTC),
                clock,
                PhotoLinks(PublicAddressProperties("https://ward42.example.org")),
                TransactionOperations.withoutTransaction(),
            )
        every { sectorScopeService.mayActIn(any(), any()) } returns true
        every { issueService.findById(issueId) } returns IssueResult.Success(issue)
        every { validationService.validate(any()) } returns ValidationResult.Valid
        every { storageService.store(any(), any()) } returns UploadResult.Success("u", "t")
        every { repository.getNextSortOrder(issueId) } returns 0
        every { repository.insertIfAbsent(any()) } returns true
        every { repository.findById(any()) } returns null
        every { repository.findById(photoId) } returns photo
    }

    @Nested
    inner class Links {
        @Test
        fun `should give the photo and thumbnail links at the public address`() {
            every { repository.findByIssueId(issueId) } returns listOf(photo)

            service.getPhotoUrls(issueId) shouldBe listOf("https://ward42.example.org/uploads/u.jpg")
            service.getThumbnailUrl(issueId) shouldBe "https://ward42.example.org/uploads/t.jpg"
        }
    }

    @Nested
    inner class Upload {
        @Test
        fun `should return Success when the reporter uploads`() {
            val result = service.uploadPhoto(issueId, file, PhotoActor.Member(reporterId))

            result.shouldBeInstanceOf<PhotoResult.Success>()
            verify(exactly = 0) { verificationService.mayVerify(any(), any()) }
        }

        @Test
        fun `should return Success when an admin uploads`() {
            service.uploadPhoto(issueId, file, admin).shouldBeInstanceOf<PhotoResult.Success>()
        }

        @Test
        fun `should return Forbidden and store nothing when the issue is outside the admin's area`() {
            every { sectorScopeService.mayActIn(adminActor, issue.sectorId) } returns false

            service.uploadPhoto(issueId, file, admin).shouldBeInstanceOf<PhotoResult.Forbidden>()
            verify(exactly = 0) { validationService.validate(any()) }
            verify(exactly = 0) { storageService.store(any(), any()) }
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should return Success when the assigned ground admin uploads`() {
            every { verificationService.mayVerify(issueId, gaId) } returns true

            service.uploadPhoto(issueId, file, PhotoActor.Member(gaId)).shouldBeInstanceOf<PhotoResult.Success>()
        }

        @Test
        fun `should return Forbidden when a ground admin not assigned to the issue uploads`() {
            every { verificationService.mayVerify(issueId, gaId) } returns false

            service.uploadPhoto(issueId, file, PhotoActor.Member(gaId)).shouldBeInstanceOf<PhotoResult.Forbidden>()
            verify(exactly = 0) { validationService.validate(any()) }
            verify(exactly = 0) { storageService.store(any(), any()) }
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should return Forbidden when another member uploads`() {
            every { verificationService.mayVerify(issueId, otherId) } returns false

            service.uploadPhoto(issueId, file, PhotoActor.Member(otherId)).shouldBeInstanceOf<PhotoResult.Forbidden>()
            verify(exactly = 0) { storageService.store(any(), any()) }
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should return IssueNotFound when the issue does not exist`() {
            every { issueService.findById(issueId) } returns IssueResult.NotFound(issueId)

            service.uploadPhoto(issueId, file, admin) shouldBe PhotoResult.IssueNotFound(issueId)
        }

        @Test
        fun `should return StorageError and save no row when the photo cannot be stored`() {
            every { storageService.store(any(), any()) } returns UploadResult.StorageError("Failed to store photo")

            service.uploadPhoto(issueId, file, admin) shouldBe PhotoResult.StorageError("Failed to store photo")
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }
    }

    @Nested
    inner class SubmittedAt {
        private val now = Instant.now(clock)
        private val reporter = PhotoActor.Member(reporterId)

        private fun savedTimeFor(submittedAt: Instant?): Instant =
            service
                .uploadPhoto(issueId, file, reporter, submittedAt = submittedAt)
                .shouldBeInstanceOf<PhotoResult.Success>()
                .photo
                .submittedAt

        @Test
        fun `should save the given time when it is in the past`() {
            val threeDaysAgo = now.minus(Duration.ofDays(3))

            savedTimeFor(threeDaysAgo) shouldBe threeDaysAgo
            verify { repository.insertIfAbsent(match { it.submittedAt == threeDaysAgo && it.createdAt == now }) }
        }

        @Test
        fun `should save the time of the upload when no time is given`() {
            savedTimeFor(null) shouldBe now
        }

        @Test
        fun `should save the time of the upload when the time is later than the clock`() {
            savedTimeFor(now.plusSeconds(1)) shouldBe now
        }
    }

    @Nested
    inner class SentAgain {
        private val newId = PhotoId.generate()
        private val reporter = PhotoActor.Member(reporterId)

        @Test
        fun `should save the photo with the id the app gave when the id is new`() {
            val result = service.uploadPhoto(issueId, file, reporter, newId)

            result.shouldBeInstanceOf<PhotoResult.Success>().photo.id shouldBe newId
            verify { repository.insertIfAbsent(match { it.id == newId }) }
            verify(exactly = 0) { storageService.store(any(), newId) }
        }

        @Test
        fun `should return AlreadyStored and store nothing when the issue has a photo with the id`() {
            service.uploadPhoto(issueId, file, reporter, photoId) shouldBe PhotoResult.AlreadyStored(photo)

            verify(exactly = 0) { storageService.store(any(), any()) }
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should return IdTaken and store nothing when a photo of another issue has the id`() {
            every { repository.findById(photoId) } returns photo.copy(issueId = IssueId.generate())

            service.uploadPhoto(issueId, file, reporter, photoId) shouldBe PhotoResult.IdTaken(photoId)

            verify(exactly = 0) { storageService.store(any(), any()) }
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should delete its two files and return AlreadyStored when another upload inserted first`() {
            val first = photo.copy(id = newId)
            every { repository.findById(newId) } returnsMany listOf(null, first)
            every { repository.insertIfAbsent(any()) } returns false

            service.uploadPhoto(issueId, file, reporter, newId) shouldBe PhotoResult.AlreadyStored(first)

            verify(exactly = 1) { storageService.delete(listOf("u", "t")) }
        }

        @Test
        fun `should return Forbidden when a stranger sends a known id`() {
            every { verificationService.mayVerify(issueId, otherId) } returns false

            service
                .uploadPhoto(issueId, file, PhotoActor.Member(otherId), photoId)
                .shouldBeInstanceOf<PhotoResult.Forbidden>()
        }
    }

    @Nested
    inner class Delete {
        @Test
        fun `should return Success when the reporter deletes`() {
            service.deletePhoto(photoId, PhotoActor.Member(reporterId)).shouldBeInstanceOf<PhotoResult.Success>()
            verify { storageService.delete(listOf(photo.fileName, photo.thumbnailFileName)) }
            verify { repository.deleteById(photoId) }
        }

        @Test
        fun `should return Success when an admin deletes`() {
            service.deletePhoto(photoId, admin).shouldBeInstanceOf<PhotoResult.Success>()
        }

        @Test
        fun `should return Forbidden and delete nothing when the issue is outside the admin's area`() {
            every { sectorScopeService.mayActIn(adminActor, issue.sectorId) } returns false

            service.deletePhoto(photoId, admin).shouldBeInstanceOf<PhotoResult.Forbidden>()
            verify(exactly = 0) { storageService.delete(any()) }
            verify(exactly = 0) { repository.deleteById(any()) }
        }

        @Test
        fun `should return Forbidden when the assigned ground admin deletes`() {
            service.deletePhoto(photoId, PhotoActor.Member(gaId)).shouldBeInstanceOf<PhotoResult.Forbidden>()
            verify(exactly = 0) { verificationService.mayVerify(any(), any()) }
            verify(exactly = 0) { storageService.delete(any()) }
            verify(exactly = 0) { repository.deleteById(any()) }
        }

        @Test
        fun `should return Forbidden when another member deletes`() {
            service.deletePhoto(photoId, PhotoActor.Member(otherId)).shouldBeInstanceOf<PhotoResult.Forbidden>()
        }

        @Test
        fun `should return NotFound when the photo does not exist`() {
            every { repository.findById(photoId) } returns null

            service.deletePhoto(photoId, admin) shouldBe PhotoResult.NotFound(photoId)
        }
    }
}
