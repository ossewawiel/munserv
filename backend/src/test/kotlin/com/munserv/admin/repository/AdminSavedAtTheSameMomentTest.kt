package com.munserv.admin.repository

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.shared.types.AdminId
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
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * A change of an administrator that a deletion overtakes between its load and its save.
 * Not @Transactional on purpose: the other thread must see the row.
 */
@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
class AdminSavedAtTheSameMomentTest {
    @Autowired
    private lateinit var adminRepository: AdminRepository

    @Autowired
    private lateinit var transaction: TransactionTemplate

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val sectorId = SectorId.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val createdAdmins = mutableListOf<AdminId>()

    @AfterEach
    fun cleanUp() {
        createdAdmins.forEach { jdbc.update("DELETE FROM admins WHERE id = ?", it.value) }
        createdAdmins.clear()
    }

    @Test
    fun `should keep a deletion made while a change of the name is under way`() {
        val id = newAdmin()

        saveOvertakenByDeletion(id) { adminRepository.update(it.copy(displayName = NEW_NAME)) }

        val row = rowOf(id)
        row["deleted_at"].shouldNotBeNull()
        row["display_name"] shouldBe NEW_NAME
    }

    @Test
    fun `should keep a deletion made while a password change is under way`() {
        val id = newAdmin()

        saveOvertakenByDeletion(id) { adminRepository.updateWithPassword(it, NEW_HASH) }

        val row = rowOf(id)
        row["deleted_at"].shouldNotBeNull()
        row["password_hash"] shouldBe NEW_HASH
    }

    /** Loads the administrator, lets another thread delete them, then saves what was loaded. */
    private fun saveOvertakenByDeletion(
        id: AdminId,
        save: (Admin) -> Unit,
    ) {
        transaction.executeWithoutResult {
            val loaded = requireNotNull(adminRepository.findById(id))
            CompletableFuture
                .runAsync { jdbc.update("UPDATE admins SET deleted_at = now() WHERE id = ?", id.value) }
                .get(OTHER_THREAD_SECONDS, TimeUnit.SECONDS)
            save(loaded)
        }
    }

    private fun rowOf(id: AdminId): Map<String, Any?> =
        jdbc.queryForMap("SELECT display_name, password_hash, deleted_at FROM admins WHERE id = ?", id.value)

    private fun newAdmin(): AdminId {
        val id = AdminId(UUID.randomUUID())
        adminRepository.save(
            Admin(
                id = id,
                sectorId = sectorId,
                email = "same-moment-${id.value}@example.com",
                displayName = "Old Name",
                role = AdminRole.SECTOR_ADMIN,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            ),
            passwordHash = "old-password-hash",
        )
        createdAdmins.add(id)
        return id
    }

    private companion object {
        const val NEW_NAME = "New Name"
        const val NEW_HASH = "new-password-hash"
        const val OTHER_THREAD_SECONDS = 10L
    }
}
