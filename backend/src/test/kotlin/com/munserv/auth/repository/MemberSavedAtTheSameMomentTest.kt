package com.munserv.auth.repository

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Email
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * A change of a member that another change overtakes between its load and its save.
 * Not @Transactional on purpose: the other thread must see the row.
 */
@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
class MemberSavedAtTheSameMomentTest {
    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var transaction: TransactionTemplate

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val sectorId = SectorId.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val createdMembers = mutableListOf<MemberId>()

    @AfterEach
    fun cleanUp() {
        createdMembers.forEach { jdbc.update("DELETE FROM members WHERE id = ?", it.value) }
        createdMembers.clear()
    }

    @Test
    fun `should keep a suspension made while a password change is under way`() {
        val id = newMember()

        saveOvertakenBy(id, { suspend(id) }) { it.withPassword(NEW_HASH, mustChange = false) }

        val row = rowOf(id)
        row["status"] shouldBe "suspended"
        row["password_hash"] shouldBe NEW_HASH
    }

    @Test
    fun `should keep a deletion made while a password change is under way`() {
        val id = newMember()

        saveOvertakenBy(id, { delete(id) }) { it.withPassword(NEW_HASH, mustChange = false) }

        val row = rowOf(id)
        row["status"] shouldBe "deleted"
        row["deleted_at"].shouldNotBeNull()
        row["password_hash"] shouldBe NEW_HASH
    }

    @Test
    fun `should keep a suspension made while a promotion to ground admin is under way`() {
        val id = newMember()

        saveOvertakenBy(id, { suspend(id) }) { it.promoteToGroundAdmin() }

        val row = rowOf(id)
        row["status"] shouldBe "suspended"
        row["is_ground_admin"] shouldBe true
    }

    /** Loads the member, lets another thread change the row, then saves the changed copy of what was loaded. */
    private fun saveOvertakenBy(
        id: MemberId,
        other: () -> Unit,
        change: (Member) -> Member,
    ) {
        transaction.executeWithoutResult {
            val loaded = requireNotNull(memberRepository.findById(id))
            CompletableFuture.runAsync(other).get(OTHER_THREAD_SECONDS, TimeUnit.SECONDS)
            memberRepository.save(change(loaded))
        }
    }

    private fun suspend(id: MemberId) {
        jdbc.update("UPDATE members SET status = 'suspended'::member_status WHERE id = ?", id.value)
    }

    private fun delete(id: MemberId) {
        jdbc.update("UPDATE members SET status = 'deleted'::member_status, deleted_at = now() WHERE id = ?", id.value)
    }

    private fun rowOf(id: MemberId): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT status::text AS status, password_hash, deleted_at, is_ground_admin FROM members WHERE id = ?",
            id.value,
        )

    private fun newMember(): MemberId {
        val id = MemberId.generate()
        val email = Email.fromString("same-moment-${id.value}@example.com")
        memberRepository.save(
            Member(
                id = id,
                sectorId = sectorId,
                email = email.value,
                emailHash = email.hash(),
                passwordHash = OLD_HASH,
                mustChangePassword = false,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Thandi",
                surname = "Nkosi",
                address = "1 Test Street",
                registrationLocation = GeoPoint(-26.13, 27.98),
                status = MemberStatus.Active,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
        )
        createdMembers.add(id)
        return id
    }

    private companion object {
        const val OLD_HASH = "old-password-hash"
        const val NEW_HASH = "new-password-hash"
        const val OTHER_THREAD_SECONDS = 10L
    }
}
