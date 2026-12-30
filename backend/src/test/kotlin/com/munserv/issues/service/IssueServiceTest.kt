package com.munserv.issues.service

import com.munserv.auth.domain.Member
import com.munserv.issues.domain.Issue
import com.munserv.issues.domain.IssueId
import com.munserv.issues.domain.IssueState
import com.munserv.issues.domain.IssueStateHistoryEntry
import com.munserv.issues.domain.IssueType
import com.munserv.issues.repository.IssueRepository
import com.munserv.issues.repository.IssueStateHistoryRepository
import com.munserv.members.service.MemberResult
import com.munserv.members.service.MemberService
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import com.munserv.support.domain.SupportGrantId
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class IssueServiceTest {
    private lateinit var repository: IssueRepository
    private lateinit var stateHistoryRepository: IssueStateHistoryRepository
    private lateinit var sectorScopeService: SectorScopeService
    private lateinit var memberService: MemberService
    private lateinit var clock: Clock
    private lateinit var service: IssueService

    private val fixedInstant = Instant.parse("2025-01-15T10:00:00Z")
    private val testIssueId = IssueId(UUID.fromString("550e8400-e29b-41d4-a716-446655440100"))
    private val testSectorId = SectorId(UUID.fromString("550e8400-e29b-41d4-a716-446655440001"))
    private val testReporterId = MemberId(UUID.fromString("550e8400-e29b-41d4-a716-446655440010"))
    private val testAdminId = AdminId(UUID.fromString("550e8400-e29b-41d4-a716-446655440020"))
    private val testLocation = GeoPoint(-26.1350, 27.9800)
    private val actor: AdminActor = AdminActor.Administrator(testAdminId)

    @BeforeEach
    fun setUp() {
        repository = mockk()
        stateHistoryRepository = mockk()
        clock = Clock.fixed(fixedInstant, ZoneId.of("UTC"))
        sectorScopeService = mockk()
        every { sectorScopeService.mayActIn(any(), any()) } returns true
        memberService = mockk()
        every { memberService.findById(testReporterId) } returns MemberResult.Success(createTestMember())
        service = IssueService(repository, stateHistoryRepository, sectorScopeService, memberService, clock)
    }

    private fun createTestMember() =
        Member(
            id = testReporterId,
            sectorId = testSectorId,
            email = "member@example.com",
            emailHash = "email-hash",
            passwordHash = null,
            phoneHash = null,
            pinHash = null,
            phone = "+27820000000",
            firstName = "Test",
            surname = "Member",
            address = "123 Test Street",
            registrationLocation = testLocation,
        )

    private fun createTestIssue(
        id: IssueId = testIssueId,
        state: IssueState = IssueState.Reported,
        heat: Int = 10,
        reportCount: Int = 1,
    ) = Issue(
        id = id,
        sectorId = testSectorId,
        reporterId = testReporterId,
        type = IssueType.POTHOLE,
        state = state,
        location = testLocation,
        address = "123 Test Street",
        description = "A large pothole",
        heat = heat,
        reportCount = reportCount,
        createdAt = fixedInstant,
        updatedAt = fixedInstant,
    )

    @Nested
    inner class FindById {
        @Test
        fun `should return Success when issue exists`() {
            val issue = createTestIssue()
            every { repository.findById(testIssueId) } returns issue

            val result = service.findById(testIssueId)

            result.shouldBeInstanceOf<IssueResult.Success>()
            (result as IssueResult.Success).issue shouldBe issue
        }

        @Test
        fun `should return NotFound when issue does not exist`() {
            every { repository.findById(testIssueId) } returns null

            val result = service.findById(testIssueId)

            result.shouldBeInstanceOf<IssueResult.NotFound>()
            (result as IssueResult.NotFound).id shouldBe testIssueId
        }
    }

    @Nested
    inner class FindAll {
        @Test
        fun `should return all issues`() {
            val issues = listOf(createTestIssue(), createTestIssue(id = IssueId.generate()))
            every { repository.findAll() } returns issues

            val result = service.findAll()

            result shouldBe issues
        }

        @Test
        fun `should return empty list when no issues exist`() {
            every { repository.findAll() } returns emptyList()

            val result = service.findAll()

            result shouldBe emptyList()
        }
    }

    @Nested
    inner class FindByReporter {
        @Test
        fun `should return issues for reporter`() {
            val issues = listOf(createTestIssue())
            every { repository.findByReporterId(testReporterId) } returns issues

            val result = service.findByReporter(testReporterId)

            result shouldBe issues
        }
    }

    @Nested
    inner class FindOpenIssues {
        @Test
        fun `should return open issues sorted by heat`() {
            val issues =
                listOf(
                    createTestIssue(heat = 80),
                    createTestIssue(id = IssueId.generate(), heat = 60),
                )
            every { repository.findOpenIssues() } returns issues

            val result = service.findOpenIssues()

            result shouldBe issues
        }
    }

    @Nested
    inner class CreateIssue {
        @Test
        fun `should create issue with initial state and default heat`() {
            val savedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()
            every { repository.insertIfAbsent(capture(savedIssueSlot)) } returns true
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val command =
                CreateIssueCommand(
                    id = null,
                    sectorId = testSectorId,
                    reporterId = testReporterId,
                    type = IssueType.POTHOLE,
                    location = testLocation,
                    address = "123 Test Street",
                    description = "A large pothole",
                )

            val result = service.create(command)

            result.shouldBeInstanceOf<IssueResult.Success>()
            val savedIssue = savedIssueSlot.captured
            savedIssue.state shouldBe IssueState.Reported
            savedIssue.heat shouldBe 10
            savedIssue.reportCount shouldBe 1
            savedIssue.createdAt shouldBe fixedInstant
            savedIssue.updatedAt shouldBe fixedInstant
        }

        @Test
        fun `should record initial state in history on creation`() {
            val savedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()
            every { repository.insertIfAbsent(capture(savedIssueSlot)) } returns true
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val command =
                CreateIssueCommand(
                    id = null,
                    sectorId = testSectorId,
                    reporterId = testReporterId,
                    type = IssueType.POTHOLE,
                    location = testLocation,
                    address = "123 Test Street",
                    description = "A large pothole",
                )

            service.create(command)

            verify(exactly = 1) { stateHistoryRepository.save(any()) }
            val historyEntry = historySlot.captured
            historyEntry.issueId shouldBe savedIssueSlot.captured.id
            historyEntry.state shouldBe IssueState.Reported
            historyEntry.changedAt shouldBe fixedInstant
            historyEntry.changedBy shouldBe null
            historyEntry.note shouldBe null
        }

        @Test
        fun `should return Unauthorized and save nothing when the sector is not the member's own`() {
            val otherSectorId = SectorId(UUID.fromString("550e8400-e29b-41d4-a716-446655440002"))

            val result = service.create(createCommand(sectorId = otherSectorId))

            result shouldBe IssueResult.Unauthorized("You can only report issues in your own sector")
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should return Unauthorized and save nothing when the reporter is not a member`() {
            every { memberService.findById(testReporterId) } returns MemberResult.NotFound(testReporterId)

            val result = service.create(createCommand(sectorId = testSectorId))

            result shouldBe IssueResult.Unauthorized("You can only report issues in your own sector")
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should save the issue with the id the app gave when the id is new`() {
            val savedIssueSlot = slot<Issue>()
            every { repository.findById(testIssueId) } returns null
            every { repository.insertIfAbsent(capture(savedIssueSlot)) } returns true
            every { stateHistoryRepository.save(any()) } answers { firstArg() }

            val result = service.create(createCommand(id = testIssueId))

            result shouldBe IssueResult.Success(savedIssueSlot.captured)
            savedIssueSlot.captured.id shouldBe testIssueId
        }

        @Test
        fun `should return AlreadyReported and save nothing when the reporter sends a known id again`() {
            val issue = createTestIssue()
            every { repository.findById(testIssueId) } returns issue

            val result = service.create(createCommand(id = testIssueId))

            result shouldBe IssueResult.AlreadyReported(issue)
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should return AlreadyReported when the reporter has moved to another sector since`() {
            val issue = createTestIssue()
            val otherSectorId = SectorId(UUID.fromString("550e8400-e29b-41d4-a716-446655440002"))
            every { repository.findById(testIssueId) } returns issue
            every { memberService.findById(testReporterId) } returns
                MemberResult.Success(createTestMember().copy(sectorId = otherSectorId))

            val result = service.create(createCommand(id = testIssueId))

            result shouldBe IssueResult.AlreadyReported(issue)
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
        }

        @Test
        fun `should return IdTaken and save nothing when the id is another member's`() {
            val otherReporterId = MemberId(UUID.fromString("550e8400-e29b-41d4-a716-446655440011"))
            every { repository.findById(testIssueId) } returns createTestIssue().copy(reporterId = otherReporterId)

            val result = service.create(createCommand(id = testIssueId))

            result shouldBe IssueResult.IdTaken(testIssueId)
            verify(exactly = 0) { repository.insertIfAbsent(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should return AlreadyReported and write no history when the insert is lost`() {
            val issue = createTestIssue()
            every { repository.findById(testIssueId) } returnsMany listOf(null, issue)
            every { repository.insertIfAbsent(any()) } returns false

            val result = service.create(createCommand(id = testIssueId))

            result shouldBe IssueResult.AlreadyReported(issue)
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        private fun createCommand(
            sectorId: SectorId = testSectorId,
            id: IssueId? = null,
        ) = CreateIssueCommand(
            id = id,
            sectorId = sectorId,
            reporterId = testReporterId,
            type = IssueType.POTHOLE,
            location = testLocation,
            address = "123 Test Street",
            description = "A large pothole",
        )
    }

    @Nested
    inner class UpdateState {
        @Test
        fun `should update state when transition is valid`() {
            val issue = createTestIssue(state = IssueState.Reported)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val result = service.updateState(testIssueId, IssueState.Confirmed, actor)

            result.shouldBeInstanceOf<IssueResult.Success>()
            val updatedIssue = updatedIssueSlot.captured
            updatedIssue.state shouldBe IssueState.Confirmed
            updatedIssue.updatedAt shouldBe fixedInstant
        }

        @Test
        fun `should record state change in history`() {
            val issue = createTestIssue(state = IssueState.Reported)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            service.updateState(testIssueId, IssueState.Confirmed, AdminActor.Administrator(testAdminId), "Confirmed by inspection")

            verify(exactly = 1) { stateHistoryRepository.save(any()) }
            val historyEntry = historySlot.captured
            historyEntry.issueId shouldBe testIssueId
            historyEntry.state shouldBe IssueState.Confirmed
            historyEntry.changedAt shouldBe fixedInstant
            historyEntry.changedBy shouldBe testAdminId
            historyEntry.note shouldBe "Confirmed by inspection"
        }

        @Test
        fun `should return Unauthorized and save nothing when the issue is outside the actor's area`() {
            every { repository.findByIdForUpdate(testIssueId) } returns createTestIssue(state = IssueState.Reported)
            every { sectorScopeService.mayActIn(actor, testSectorId) } returns false

            val result = service.updateState(testIssueId, IssueState.Confirmed, actor)

            result.shouldBeInstanceOf<IssueResult.Unauthorized>()
            verify(exactly = 0) { repository.save(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should record state change with null actor when a support grant acts`() {
            val issue = createTestIssue(state = IssueState.Reported)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            service.updateState(testIssueId, IssueState.Confirmed, AdminActor.SupportGrant(SupportGrantId.generate()))

            val historyEntry = historySlot.captured
            historyEntry.changedBy shouldBe null
            historyEntry.note shouldBe null
        }

        @Test
        fun `should return NotFound when issue does not exist`() {
            every { repository.findByIdForUpdate(testIssueId) } returns null

            val result = service.updateState(testIssueId, IssueState.Confirmed, actor)

            result.shouldBeInstanceOf<IssueResult.NotFound>()
        }

        @Test
        fun `should return InvalidTransition when transition is not allowed`() {
            val issue = createTestIssue(state = IssueState.Reported)
            every { repository.findByIdForUpdate(testIssueId) } returns issue

            val result = service.updateState(testIssueId, IssueState.Fixed, actor)

            result.shouldBeInstanceOf<IssueResult.InvalidTransition>()
            val invalidTransition = result as IssueResult.InvalidTransition
            invalidTransition.from shouldBe IssueState.Reported
            invalidTransition.to shouldBe IssueState.Fixed
        }

        @Test
        fun `should transition Confirmed to InProgress`() {
            val issue = createTestIssue(state = IssueState.Confirmed)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val result = service.updateState(testIssueId, IssueState.InProgress, actor)

            result.shouldBeInstanceOf<IssueResult.Success>()
            updatedIssueSlot.captured.state shouldBe IssueState.InProgress
        }

        @Test
        fun `should transition InProgress to Fixed`() {
            val issue = createTestIssue(state = IssueState.InProgress)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val result = service.updateState(testIssueId, IssueState.Fixed, actor)

            result.shouldBeInstanceOf<IssueResult.Success>()
            updatedIssueSlot.captured.state shouldBe IssueState.Fixed
        }

        @Test
        fun `should transition Fixed to Reopened`() {
            val issue = createTestIssue(state = IssueState.Fixed)
            val updatedIssueSlot = slot<Issue>()
            val historySlot = slot<IssueStateHistoryEntry>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val result = service.updateState(testIssueId, IssueState.Reopened, actor)

            result.shouldBeInstanceOf<IssueResult.Success>()
            updatedIssueSlot.captured.state shouldBe IssueState.Reopened
        }

        @Test
        fun `should not allow transition from Rejected`() {
            val issue = createTestIssue(state = IssueState.Rejected)
            every { repository.findByIdForUpdate(testIssueId) } returns issue

            val result = service.updateState(testIssueId, IssueState.Confirmed, actor)

            result.shouldBeInstanceOf<IssueResult.InvalidTransition>()
        }
    }

    @Nested
    inner class ApplyVerificationOutcome {
        private val groundAdmin = MemberId.generate()

        @Test
        fun `should save the state and name the ground admin when the move is legal`() {
            val historySlot = slot<IssueStateHistoryEntry>()
            every { repository.findByIdForUpdate(testIssueId) } returns createTestIssue(state = IssueState.Reported)
            every { repository.save(any()) } answers { firstArg() }
            every { stateHistoryRepository.save(capture(historySlot)) } answers { historySlot.captured }

            val result = service.applyVerificationOutcome(testIssueId, IssueState.Confirmed, groundAdmin)

            result.shouldBeInstanceOf<IssueResult.Success>()
            historySlot.captured.state shouldBe IssueState.Confirmed
            historySlot.captured.changedByMember shouldBe groundAdmin
            historySlot.captured.changedBy shouldBe null
            historySlot.captured.changedByGrant shouldBe null
        }

        @Test
        fun `should save nothing when the move is not legal`() {
            every { repository.findByIdForUpdate(testIssueId) } returns createTestIssue(state = IssueState.Rejected)

            val result = service.applyVerificationOutcome(testIssueId, IssueState.Confirmed, groundAdmin)

            result.shouldBeInstanceOf<IssueResult.InvalidTransition>()
            verify(exactly = 0) { repository.save(any()) }
            verify(exactly = 0) { stateHistoryRepository.save(any()) }
        }

        @Test
        fun `should return NotFound when the issue does not exist`() {
            every { repository.findByIdForUpdate(testIssueId) } returns null

            val result = service.applyVerificationOutcome(testIssueId, IssueState.Confirmed, groundAdmin)

            result.shouldBeInstanceOf<IssueResult.NotFound>()
        }
    }

    @Nested
    inner class GetStateHistory {
        @Test
        fun `should return state history for issue`() {
            val historyEntries =
                listOf(
                    IssueStateHistoryEntry(
                        id =
                            com.munserv.issues.domain.IssueStateHistoryId
                                .generate(),
                        issueId = testIssueId,
                        state = IssueState.Reported,
                        changedAt = fixedInstant.minusSeconds(3600),
                        changedBy = null,
                        note = null,
                    ),
                    IssueStateHistoryEntry(
                        id =
                            com.munserv.issues.domain.IssueStateHistoryId
                                .generate(),
                        issueId = testIssueId,
                        state = IssueState.Confirmed,
                        changedAt = fixedInstant,
                        changedBy = testAdminId,
                        note = "Confirmed",
                    ),
                )
            every { stateHistoryRepository.findByIssueId(testIssueId) } returns historyEntries

            val result = service.getStateHistory(testIssueId)

            result shouldBe historyEntries
        }

        @Test
        fun `should return empty list when no history exists`() {
            every { stateHistoryRepository.findByIssueId(testIssueId) } returns emptyList()

            val result = service.getStateHistory(testIssueId)

            result shouldBe emptyList()
        }
    }

    @Nested
    inner class GetStateHistories {
        @Test
        fun `should group state history by issue when ids are given`() {
            val otherIssueId = IssueId.generate()
            val first =
                IssueStateHistoryEntry(
                    com.munserv.issues.domain.IssueStateHistoryId
                        .generate(),
                    testIssueId,
                    IssueState.Reported,
                    fixedInstant,
                    null,
                    null,
                )
            val second =
                first.copy(
                    id =
                        com.munserv.issues.domain.IssueStateHistoryId
                            .generate(),
                    issueId = otherIssueId,
                )
            every { stateHistoryRepository.findByIssueIds(listOf(testIssueId, otherIssueId)) } returns listOf(first, second)

            val result = service.getStateHistories(listOf(testIssueId, otherIssueId))

            result shouldBe mapOf(testIssueId to listOf(first), otherIssueId to listOf(second))
        }

        @Test
        fun `should not query when no ids are given`() {
            val result = service.getStateHistories(emptyList())

            result shouldBe emptyMap()
            verify(exactly = 0) { stateHistoryRepository.findByIssueIds(any()) }
        }
    }

    @Nested
    inner class IncrementReportCount {
        @Test
        fun `should increment report count and recalculate heat`() {
            val issue = createTestIssue(reportCount = 1, heat = 10)
            val updatedIssueSlot = slot<Issue>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }

            val result = service.incrementReportCount(testIssueId)

            result.shouldBeInstanceOf<IssueResult.Success>()
            val updatedIssue = updatedIssueSlot.captured
            updatedIssue.reportCount shouldBe 2
            // Heat increases based on report count
            updatedIssue.heat shouldBe 15
        }

        @Test
        fun `should return NotFound when issue does not exist`() {
            every { repository.findByIdForUpdate(testIssueId) } returns null

            val result = service.incrementReportCount(testIssueId)

            result.shouldBeInstanceOf<IssueResult.NotFound>()
        }

        @Test
        fun `should cap heat at 100`() {
            val issue = createTestIssue(reportCount = 19, heat = 95)
            val updatedIssueSlot = slot<Issue>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }

            val result = service.incrementReportCount(testIssueId)

            result.shouldBeInstanceOf<IssueResult.Success>()
            updatedIssueSlot.captured.heat shouldBe 100
        }
    }

    @Nested
    inner class UpdateHeat {
        @Test
        fun `should update heat value`() {
            val issue = createTestIssue(heat = 10)
            val updatedIssueSlot = slot<Issue>()

            every { repository.findByIdForUpdate(testIssueId) } returns issue
            every { repository.save(capture(updatedIssueSlot)) } answers { updatedIssueSlot.captured }

            val result = service.updateHeat(testIssueId, 75)

            result.shouldBeInstanceOf<IssueResult.Success>()
            updatedIssueSlot.captured.heat shouldBe 75
        }

        @Test
        fun `should return NotFound when issue does not exist`() {
            every { repository.findByIdForUpdate(testIssueId) } returns null

            val result = service.updateHeat(testIssueId, 50)

            result.shouldBeInstanceOf<IssueResult.NotFound>()
        }
    }
}
