package com.munserv.issues.repository

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.issues.domain.IssueId
import com.munserv.issues.domain.IssueState
import com.munserv.issues.domain.IssueStateHistoryEntry
import com.munserv.issues.domain.IssueStateHistoryId
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.JpaSupportGrantRepositoryImpl
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import java.time.Instant
import java.util.UUID

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestContainersConfig::class, JpaIssueStateHistoryRepository::class, JpaSupportGrantRepositoryImpl::class)
@ResourceLock(SeedPodGrantLock.KEY)
class IssueStateHistoryRepositoryTest {
    @Autowired
    private lateinit var repository: IssueStateHistoryRepository

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    private val testIssueId = IssueId(UUID.fromString("550e8400-e29b-41d4-a716-446655440100"))
    private val testAdminId = AdminId(UUID.fromString("550e8400-e29b-41d4-a716-446655440020"))

    @Nested
    inner class Save {
        @Test
        fun `should save history entry`() {
            val entry =
                IssueStateHistoryEntry(
                    id = IssueStateHistoryId.generate(),
                    issueId = testIssueId,
                    state = IssueState.Confirmed,
                    changedAt = Instant.now(),
                    changedBy = testAdminId,
                    note = "Test note",
                )

            val saved = repository.save(entry)

            saved.id shouldBe entry.id
            saved.issueId shouldBe entry.issueId
            saved.state shouldBe entry.state
            saved.changedBy shouldBe entry.changedBy
            saved.note shouldBe entry.note
        }

        @Test
        fun `should save entry with null actor`() {
            val entry =
                IssueStateHistoryEntry(
                    id = IssueStateHistoryId.generate(),
                    issueId = testIssueId,
                    state = IssueState.Reported,
                    changedAt = Instant.now(),
                    changedBy = null,
                    note = null,
                )

            val saved = repository.save(entry)

            saved.changedBy shouldBe null
            saved.note shouldBe null
        }
    }

    @Nested
    inner class SaveActor {
        @Test
        fun `should save entry with a ground admin actor`() {
            val member = MemberId(UUID.fromString("550e8400-e29b-41d4-a716-446655440010"))

            val saved = saveAndReload(entryWith(member = member))

            saved.changedByMember shouldBe member
            saved.changedBy shouldBe null
            saved.changedByGrant shouldBe null
        }

        @Test
        fun `should save entry with a support grant actor`() {
            val grant = saveGrant()

            val saved = saveAndReload(entryWith(grant = grant))

            saved.changedByGrant shouldBe grant
            saved.changedBy shouldBe null
            saved.changedByMember shouldBe null
        }

        private fun entryWith(
            member: MemberId? = null,
            grant: SupportGrantId? = null,
        ) = IssueStateHistoryEntry(
            id = IssueStateHistoryId.generate(),
            issueId = testIssueId,
            state = IssueState.Confirmed,
            changedAt = Instant.now(),
            changedBy = null,
            note = null,
            changedByMember = member,
            changedByGrant = grant,
        )

        /** The query flushes the insert, so the foreign keys and the one actor check run. */
        private fun saveAndReload(entry: IssueStateHistoryEntry): IssueStateHistoryEntry {
            repository.save(entry)
            return repository.findByIssueId(testIssueId).single { it.id == entry.id }
        }

        private fun saveGrant(): SupportGrantId =
            supportGrantRepository
                .save(
                    SupportGrant.create(
                        id = SupportGrantId.generate(),
                        podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000"),
                        grantedRole = AdminRole.SECTOR_ADMIN,
                        purpose = "Investigate duplicate issue reports in sector 3",
                        grantedBy = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031"),
                        grantedAt = Instant.now(),
                    ),
                ).id
    }

    @Nested
    inner class FindByIssueIds {
        @Test
        fun `should return entries of every given issue ordered by changedAt`() {
            val second = IssueId(UUID.fromString("550e8400-e29b-41d4-a716-446655440102"))

            val history = repository.findByIssueIds(listOf(testIssueId, second))

            history.map { it.issueId }.toSet() shouldBe setOf(testIssueId, second)
            history.zipWithNext().forEach { (earlier, later) ->
                (earlier.changedAt <= later.changedAt) shouldBe true
            }
        }
    }

    @Nested
    inner class FindByIssueId {
        @Test
        fun `should return history entries ordered by changedAt ascending`() {
            // The seed data includes history for issue 550e8400-e29b-41d4-a716-446655440100
            val history = repository.findByIssueId(testIssueId)

            history.shouldHaveSize(1) // Seed data has one entry for this issue
            history[0].issueId shouldBe testIssueId
            history[0].state shouldBe IssueState.Reported
        }

        @Test
        fun `should return empty list for issue with no history`() {
            val nonExistentIssueId = IssueId(UUID.randomUUID())

            val history = repository.findByIssueId(nonExistentIssueId)

            history.shouldBeEmpty()
        }

        @Test
        fun `should return multiple entries in chronological order`() {
            // Issue 550e8400-e29b-41d4-a716-446655440102 has at least 3 history entries in seed data
            val issueWithMultipleHistory = IssueId(UUID.fromString("550e8400-e29b-41d4-a716-446655440102"))

            val history = repository.findByIssueId(issueWithMultipleHistory)

            // Verify at least the expected seed data entries exist
            (history.size >= 3) shouldBe true
            // First 3 entries should match seed data
            history[0].state shouldBe IssueState.Reported
            history[1].state shouldBe IssueState.Confirmed
            history[2].state shouldBe IssueState.InProgress
            // Verify chronological order
            history.zipWithNext().forEach { (earlier, later) ->
                (earlier.changedAt <= later.changedAt) shouldBe true
            }
        }
    }
}
