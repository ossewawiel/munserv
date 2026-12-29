package com.munserv.integration

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.photos.service.PhotoStorageService
import com.munserv.photos.service.UploadResult
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.MemberId
import com.ninjasquad.springmockk.MockkBean
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.multipart
import org.springframework.test.web.servlet.request
import tools.jackson.databind.ObjectMapper
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.UUID
import javax.imageio.ImageIO

/**
 * Proves exit M1-3 of specs/requirements/v1.md.
 * Not @Transactional on purpose: each call must commit, so that the rows read here are the rows PostgreSQL kept.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class SectorScopeAndHistoryExitTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @MockkBean
    private lateinit var storageService: PhotoStorageService

    /** Every route that the area check guards. [sectorRole] is the lowest sector role that may call it. */
    enum class Route(
        val method: HttpMethod,
        val path: String,
        val body: String = "{}",
        val sectorRole: String = "sector_admin",
        val changesRows: Boolean = true,
    ) {
        CHANGE_STATE(HttpMethod.PATCH, "/issues/{issue}/state", """{"state":"confirmed"}"""),
        REQUEST_VERIFICATION(HttpMethod.POST, "/issues/{issue}/request-verification", """{"type":"existence"}"""),
        OVERRIDE_STATE(HttpMethod.POST, "/issues/{issue}/override-state", """{"state":"confirmed"}""", "sector_chief"),
        UPLOAD_PHOTO(HttpMethod.POST, "/issues/{issue}/photos"),
        DELETE_PHOTO(HttpMethod.DELETE, "/photos/{photo}"),

        LIST_MEMBERS(HttpMethod.GET, "/admin/members?sectorId={sector}", changesRows = false),
        COUNT_PENDING_MEMBERS(HttpMethod.GET, "/admin/members/pending-count?sectorId={sector}", changesRows = false),
        APPROVE_MEMBER(HttpMethod.POST, "/admin/members/{candidate}/approve"),
        REJECT_MEMBER(HttpMethod.DELETE, "/admin/members/{candidate}"),
        READ_SETTINGS(HttpMethod.GET, "/sectors/{sector}/settings", sectorRole = "sector_chief", changesRows = false),
        CHANGE_SETTINGS(HttpMethod.PATCH, "/sectors/{sector}/settings", """{"minimumGroundAdmins":9}""", "sector_chief"),

        INVITE(HttpMethod.POST, "/members/{reporter}/ground-admin/invite"),
        REVOKE_INVITATION(HttpMethod.DELETE, "/members/{invited}/ground-admin/invite/{invitation}"),
        APPROVE_APPLICATION(HttpMethod.POST, "/members/{applicant}/ground-admin/approve", """{"applicationId":"{application}"}"""),
        DECLINE_APPLICATION(
            HttpMethod.POST,
            "/members/{applicant}/ground-admin/decline",
            """{"applicationId":"{application}","reason":"not now"}""",
        ),
        REVOKE_ROLE(HttpMethod.POST, "/members/{groundAdmin}/ground-admin/revoke", """{"reason":"checking"}"""),
        CHANGE_ROLE_STATUS(HttpMethod.PATCH, "/members/{groundAdmin}/ground-admin/status", """{"status":"on_hold"}"""),
        LIST_GROUND_ADMINS(HttpMethod.GET, "/sectors/{sector}/ground-admins", changesRows = false),

        APPROVE_APPLICATION_MESSAGE(HttpMethod.POST, "/messages/{applicationMessage}/action", """{"action":"approve"}"""),
        REJECT_APPLICATION_MESSAGE(
            HttpMethod.POST,
            "/messages/{applicationMessage}/action",
            """{"action":"reject","note":"not now"}""",
        ),
        APPROVE_STEP_DOWN_MESSAGE(HttpMethod.POST, "/messages/{stepDownMessage}/action", """{"action":"approve"}"""),
    }

    private val podId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
    private val ward = UUID.randomUUID()
    private val otherWard = UUID.randomUUID()
    private val sector = UUID.randomUUID()
    private val otherSector = UUID.randomUUID()

    private val reporter = UUID.randomUUID()
    private val groundAdmin = UUID.randomUUID()

    @BeforeEach
    fun createTwoWardsWithASectorEach() {
        every { storageService.store(any(), any()) } returns UploadResult.Success("u", "t")
        every { storageService.delete(any()) } returns true

        listOf(ward to sector, otherWard to otherSector).forEach { (wardId, sectorId) ->
            jdbc.update("INSERT INTO wards (id, pod_id, name) VALUES (?, ?, ?)", wardId, podId, "Ward $wardId")
            jdbc.update(
                "INSERT INTO sectors (id, pod_id, ward_id, name, center) " +
                    "VALUES (?, ?, ?, ?, ST_SetSRID(ST_MakePoint(27.98, -26.13), 4326)::geography)",
                sectorId,
                podId,
                wardId,
                "Sector $sectorId",
            )
            jdbc.update("INSERT INTO sector_settings (sector_id) VALUES (?)", sectorId)
        }
        insertMember(reporter)
        insertMember(groundAdmin)
    }

    @AfterEach
    fun removeThem() {
        listOf(sector, otherSector).forEach { id ->
            jdbc.update(
                "DELETE FROM messages WHERE recipient_id IN (SELECT id FROM members WHERE sector_id = ?) " +
                    "OR sender_id IN (SELECT id FROM members WHERE sector_id = ?)",
                id,
                id,
            )
            jdbc.update("DELETE FROM issues WHERE sector_id = ?", id)
        }
        listOf(sector to ward, otherSector to otherWard).forEach { (sectorId, wardId) ->
            jdbc.update("DELETE FROM members WHERE sector_id = ?", sectorId)
            jdbc.update("DELETE FROM admins WHERE sector_id = ? OR ward_id = ?", sectorId, wardId)
            jdbc.update("DELETE FROM sectors WHERE id = ?", sectorId)
            jdbc.update("DELETE FROM wards WHERE id = ?", wardId)
        }
    }

    // ---------- rows ----------

    private fun insertMember(
        id: UUID,
        sectorId: UUID = sector,
        status: String = "active",
    ): UUID {
        jdbc.update(
            "INSERT INTO members (id, sector_id, email, email_hash, must_change_password, phone, first_name, surname, " +
                "address, registration_location, status) VALUES (?, ?, ?, ?, false, '+27821234567', 'Exit', 'Member', " +
                "'1 Test Street', ST_SetSRID(ST_MakePoint(27.98, -26.13), 4326)::geography, ?::member_status)",
            id,
            sectorId,
            "$id@example.com",
            "hash-$id",
            status,
        )
        return id
    }

    private fun giveGroundAdminTheRole() {
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active', " +
                "ground_admin_since = now() - interval '1 day' WHERE id = ?",
            groundAdmin,
        )
    }

    private fun insertAdmin(
        role: String,
        sectorId: UUID? = null,
        wardId: UUID? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO admins (id, sector_id, ward_id, email, password_hash, display_name, role) " +
                "VALUES (?, ?, ?, ?, 'unused', 'Exit Admin', ?::admin_role)",
            id,
            sectorId,
            wardId,
            "$id@example.com",
            role,
        )
        return id
    }

    private fun insertApplication(
        memberId: UUID,
        type: String,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO ground_admin_applications (id, member_id, sector_id, type) VALUES (?, ?, ?, ?)",
            id,
            memberId,
            sector,
            type,
        )
        return id
    }

    private fun insertMessage(
        type: String,
        holder: UUID,
        sender: UUID,
        about: UUID,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO messages (id, type, title, body, recipient_id, recipient_type, sender_id, sender_type, " +
                "related_entity_id, action_type) " +
                "VALUES (?, ?::message_type, 't', 'b', ?, 'admin', ?, 'member', ?, 'approve_reject')",
            id,
            type,
            holder,
            sender,
            about,
        )
        return id
    }

    /** What each `{name}` in a [Route] stands for, for one caller. The messages are the caller's own. */
    private fun targetsFor(callers: List<UUID>): Map<UUID, Map<String, UUID>> {
        giveGroundAdminTheRole()
        val issue = report(reporter, sector)
        val photo = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO issue_photos (id, issue_id, file_name, thumbnail_file_name, sort_order) VALUES (?, ?, 'u', 't', 0)",
            photo,
            issue,
        )
        val applicant = insertMember(UUID.randomUUID())
        val invited = insertMember(UUID.randomUUID())
        val application = insertApplication(applicant, "application")
        val shared =
            mapOf(
                "sector" to sector,
                "issue" to issue,
                "photo" to photo,
                "candidate" to insertMember(UUID.randomUUID(), status = "pending_approval"),
                "reporter" to reporter,
                "groundAdmin" to groundAdmin,
                "applicant" to applicant,
                "application" to application,
                "invited" to invited,
                "invitation" to insertApplication(invited, "invitation"),
            )
        return callers.associateWith { caller ->
            shared +
                mapOf(
                    "applicationMessage" to insertMessage("ground_admin_application", caller, applicant, application),
                    "stepDownMessage" to insertMessage("ground_admin_stepdown_request", caller, groundAdmin, groundAdmin),
                )
        }
    }

    private fun rows(
        table: String,
        where: String,
        vararg args: Any,
    ): List<String?> = jdbc.queryForList("SELECT t::text FROM $table t WHERE $where ORDER BY id", String::class.java, *args)

    /** Every column of every row in the sector that one of the routes can change, and all messages. */
    private fun snapshot(): Map<String, List<String?>> {
        val ofIssue = "issue_id IN (SELECT id FROM issues WHERE sector_id = ?)"
        return mapOf(
            "issues" to rows("issues", "sector_id = ?", sector),
            "history" to rows("issue_state_history", ofIssue, sector),
            "verifications" to rows("issue_verifications", ofIssue, sector),
            "photos" to rows("issue_photos", ofIssue, sector),
            "members" to rows("members", "sector_id = ?", sector),
            "applications" to rows("ground_admin_applications", "sector_id = ?", sector),
            "settings" to rows("sector_settings", "sector_id = ?", sector),
            "messages" to rows("messages", "true"),
        )
    }

    // ---------- calls ----------

    private fun call(
        method: HttpMethod,
        path: String,
        body: String,
        callerId: UUID,
        role: String,
    ): ResultActionsDsl =
        mockMvc.request(method, "/api/v1$path") {
            header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(callerId), role)}")
            contentType = MediaType.APPLICATION_JSON
            content = body
        }

    private fun call(
        route: Route,
        admin: UUID,
        targets: Map<String, UUID>,
    ): ResultActionsDsl {
        fun String.filled() = targets.entries.fold(this) { text, (name, id) -> text.replace("{$name}", id.toString()) }
        if (route != Route.UPLOAD_PHOTO) return call(route.method, route.path.filled(), route.body.filled(), admin, "admin")

        val png = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB), "png", it) }
        return mockMvc.multipart("/api/v1${route.path.filled()}") {
            file(MockMultipartFile("file", "t.png", MediaType.IMAGE_PNG_VALUE, png.toByteArray()))
            header("Authorization", "Bearer ${jwtService.generateAccessToken(MemberId(admin), "admin")}")
        }
    }

    private fun reportCall(
        member: UUID,
        sectorId: UUID,
    ): ResultActionsDsl =
        call(
            HttpMethod.POST,
            "/issues",
            """{"type":"pothole","sectorId":"$sectorId","latitude":-26.13,"longitude":27.98,"description":"Exit M1-3"}""",
            member,
            "member",
        )

    private fun idIn(result: ResultActionsDsl): UUID {
        val body =
            result
                .andExpect { status { is2xxSuccessful() } }
                .andReturn()
                .response.contentAsString
        return UUID.fromString(objectMapper.readTree(body).get("id").asString())
    }

    private fun report(
        member: UUID,
        sectorId: UUID,
    ): UUID = idIn(reportCall(member, sectorId))

    // ---------- an admin outside the sector ----------

    private fun assertRefusedOutsideAndAllowedInside(
        route: Route,
        outsider: UUID,
        insider: UUID,
    ) {
        val targets = targetsFor(listOf(outsider, insider))
        val before = snapshot()

        call(route, outsider, targets.getValue(outsider)).andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        snapshot() shouldBe before
        verify(exactly = 0) { storageService.store(any(), any()) }
        verify(exactly = 0) { storageService.delete(any()) }

        // The same call on the same rows, so only the area can have caused the refusal.
        call(route, insider, targets.getValue(insider)).andExpect { status { is2xxSuccessful() } }
        if (route.changesRows) snapshot() shouldNotBe before
    }

    @ParameterizedTest(name = "{displayName}[{index}]")
    @EnumSource
    fun `should answer 403 and change nothing when the admin is of another sector`(route: Route) {
        assertRefusedOutsideAndAllowedInside(
            route,
            outsider = insertAdmin(route.sectorRole, sectorId = otherSector),
            insider = insertAdmin(route.sectorRole, sectorId = sector),
        )
    }

    @ParameterizedTest(name = "{displayName}[{index}]")
    @EnumSource
    fun `should answer 403 and change nothing when the sector is outside the admin's ward`(route: Route) {
        assertRefusedOutsideAndAllowedInside(
            route,
            outsider = insertAdmin("ward_admin", wardId = otherWard),
            insider = insertAdmin("ward_admin", wardId = ward),
        )
    }

    // ---------- a member in another sector ----------

    @Test
    fun `should answer 403 and create no issue when a member reports in another sector`() {
        fun counts() = listOf("issues", "issue_state_history").map { jdbc.queryForObject("SELECT count(*) FROM $it", Long::class.java) }
        val before = counts()

        reportCall(reporter, otherSector).andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }
        counts() shouldBe before

        reportCall(reporter, sector).andExpect { status { isCreated() } }
        counts() shouldBe before.map { requireNotNull(it) + 1 }
    }

    // ---------- verification outcomes ----------

    private fun history(issue: UUID): List<Map<String, Any?>> =
        jdbc.queryForList(
            "SELECT id, state::text AS state, changed_by, changed_by_member_id, changed_by_grant_id " +
                "FROM issue_state_history WHERE issue_id = ?",
            issue,
        )

    private fun stateOf(issue: UUID): String? =
        jdbc.queryForObject("SELECT state::text FROM issues WHERE id = ?", String::class.java, issue)

    /** Reports an issue, brings it to the state that [type] asks about, and lets the ground admin answer [outcome]. */
    private fun historyRowsAddedBy(
        type: String,
        outcome: String,
        issue: UUID,
    ): List<Map<String, Any?>> {
        giveGroundAdminTheRole()
        val admin = insertAdmin("sector_admin", sectorId = sector)
        if (type == "fix") {
            listOf("confirmed", "in_progress", "fixed").forEach { state ->
                call(HttpMethod.PATCH, "/issues/$issue/state", """{"state":"$state"}""", admin, "admin")
                    .andExpect { status { isOk() } }
            }
        }
        val verification = idIn(call(HttpMethod.POST, "/issues/$issue/request-verification", """{"type":"$type"}""", admin, "admin"))
        val before = history(issue)
        val reason = if (outcome == "cannot_verify") "\"cannot_find\"" else "null"

        call(
            HttpMethod.POST,
            "/issues/$issue/verify",
            """{"verificationId":"$verification","result":"$outcome","reason":$reason}""",
            groundAdmin,
            "member",
        ).andExpect { status { isOk() } }

        jdbc.queryForMap("SELECT status, result, verified_by FROM issue_verifications WHERE id = ?", verification) shouldBe
            mapOf("status" to "completed", "result" to outcome, "verified_by" to groundAdmin)
        return history(issue) - before.toSet()
    }

    @ParameterizedTest(name = "{displayName}[{index}]")
    @CsvSource("existence,confirmed,confirmed", "existence,not_found,rejected", "fix,not_fixed,reopened")
    fun `should write one history row that names the ground admin when an outcome changes the state`(
        type: String,
        outcome: String,
        newState: String,
    ) {
        val issue = report(reporter, sector)

        val added = historyRowsAddedBy(type, outcome, issue)

        stateOf(issue) shouldBe newState
        added.map { it - "id" } shouldBe
            listOf(
                mapOf(
                    "state" to newState,
                    "changed_by" to null,
                    "changed_by_member_id" to groundAdmin,
                    "changed_by_grant_id" to null,
                ),
            )
    }

    @ParameterizedTest(name = "{displayName}[{index}]")
    @CsvSource("existence,cannot_verify,reported", "fix,cannot_verify,fixed", "fix,confirmed,fixed")
    fun `should write no history row when an outcome leaves the state alone`(
        type: String,
        outcome: String,
        sameState: String,
    ) {
        val issue = report(reporter, sector)

        val added = historyRowsAddedBy(type, outcome, issue)

        stateOf(issue) shouldBe sameState
        added shouldBe emptyList()
    }
}
