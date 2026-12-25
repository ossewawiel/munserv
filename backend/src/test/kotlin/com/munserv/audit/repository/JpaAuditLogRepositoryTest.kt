package com.munserv.audit.repository

import com.munserv.TestContainersConfig
import com.munserv.audit.domain.AuditAction
import com.munserv.audit.domain.AuditActorType
import com.munserv.audit.domain.AuditLog
import com.munserv.shared.types.PodId
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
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
@Import(TestContainersConfig::class, JpaAuditLogRepositoryImpl::class)
class JpaAuditLogRepositoryTest {
    @Autowired
    private lateinit var repository: AuditLogRepository

    private val podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")

    private fun entry(
        action: AuditAction,
        createdAt: Instant,
    ): AuditLog =
        AuditLog(
            id = UUID.randomUUID(),
            podId = podId,
            action = action,
            actorEmail = "support@munserv.example.com",
            actorType = AuditActorType.SUPER_USER,
            targetType = null,
            targetId = null,
            details = mapOf("reason" to "test"),
            ipAddress = null,
            userAgent = null,
            createdAt = createdAt,
        )

    @Test
    fun `should return only the given action newest first when finding by pod and action`() {
        // Arrange
        val entryAt10 = repository.save(entry(AuditAction.SUPPORT_ACCESS_LOGIN, Instant.parse("2026-12-25T10:00:00Z")))
        repository.save(entry(AuditAction.SUPPORT_ACCESS_GRANTED, Instant.parse("2026-12-25T11:00:00Z")))
        val entryAt12 = repository.save(entry(AuditAction.SUPPORT_ACCESS_LOGIN, Instant.parse("2026-12-25T12:00:00Z")))

        // Act
        val result = repository.findByPodIdAndAction(podId, AuditAction.SUPPORT_ACCESS_LOGIN)

        // Assert
        result shouldBe listOf(entryAt12, entryAt10)
    }
}
