package com.munserv.admin.api

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.MemberId
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Proof of exit M9-3 (`specs/requirements/exits.yaml`). It asks over HTTP, as a pod admin, about a
 * sector of its own, so that it does not depend on how the dashboard counts or on the demo data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class AverageDaysToFixTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    private val podId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val podAdminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440032")
    private val memberId = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")

    @Test
    @Transactional
    fun `should answer 3,5 days when one issue took 2 days to fix and another took 5`() {
        val sectorId = createSector()
        createFixedIssue(sectorId, reportedDaysAgo = 12, fixedDaysAgo = 10)
        createFixedIssue(sectorId, reportedDaysAgo = 25, fixedDaysAgo = 20)

        mockMvc
            .get("/api/v1/admin/dashboard") {
                header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(podAdminId), "admin")}")
                param("sectorId", sectorId.toString())
            }.andExpect {
                status { isOk() }
                jsonPath("$.stats.avgResolutionDays") { value(3.5) }
            }
    }

    private fun createSector(): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO sectors (id, pod_id, name, center) VALUES (?, ?, 'Average days', ST_GeogFromText('POINT(28 -26)'))",
            id,
            podId,
        )
        return id
    }

    private fun createFixedIssue(
        sectorId: UUID,
        reportedDaysAgo: Int,
        fixedDaysAgo: Int,
    ) {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO issues (id, sector_id, reporter_id, type, state, location, created_at)
            VALUES (?, ?, ?, 'pothole', 'fixed', ST_GeogFromText('POINT(28 -26)'), now() - make_interval(days => ?))
            """,
            id,
            sectorId,
            memberId,
            reportedDaysAgo,
        )
        listOf("reported" to reportedDaysAgo, "fixed" to fixedDaysAgo).forEach { (state, daysAgo) ->
            jdbc.update(
                """
                INSERT INTO issue_state_history (issue_id, state, changed_at)
                VALUES (?, ?::issue_state, now() - make_interval(days => ?))
                """,
                id,
                state,
                daysAgo,
            )
        }
    }
}
