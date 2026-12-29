package com.munserv.groundadmin.api

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import com.munserv.support.SeedPodGrantLock
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.NullSource
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID

/** Not @Transactional on purpose: the messages must be committed before the inbox is read. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class GroundAdminMessageFlowTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @Autowired
    private lateinit var memberRepository: MemberRepository

    private val sectorUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
    private val otherSectorUuid = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")
    private val sectorAdminId = UUID.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val sectorChiefId = UUID.fromString("550e8400-e29b-41d4-a716-446655440021")

    private val members = mutableListOf<UUID>()
    private val admins = mutableListOf<UUID>()
    private lateinit var startedAt: Instant

    @BeforeEach
    fun markStart() {
        startedAt = Instant.now()
    }

    @AfterEach
    fun cleanUp() {
        jdbc.update("DELETE FROM messages WHERE created_at >= ?", Timestamp.from(startedAt))
        members.forEach { id ->
            jdbc.update("DELETE FROM ground_admin_applications WHERE member_id = ?", id)
            memberRepository.delete(MemberId(id))
        }
        members.clear()
        admins.forEach { jdbc.update("DELETE FROM admins WHERE id = ?", it) }
        admins.clear()
    }

    @ParameterizedTest
    @ValueSource(strings = ["ground_admin_application", "ground_admin_stepdown_request"])
    fun `should message only the live admins of the sector when a member applies or steps down`(type: String) {
        val neighbour = newMember()
        val acting = newMember()
        val extraAdmin = newAdmin(sectorUuid)
        newAdmin(sectorUuid, deleted = true)
        newAdmin(otherSectorUuid)

        if (type == "ground_admin_application") apply(acting) else stepDown(acting)

        val recipients =
            jdbc.queryForList(
                "SELECT recipient_type || ':' || recipient_id FROM messages WHERE type::text = ? AND sender_id = ?",
                String::class.java,
                type,
                acting,
            )
        recipients shouldContainExactlyInAnyOrder listOf(sectorAdminId, sectorChiefId, extraAdmin).map { "admin:$it" }

        val inbox = inboxOf(sectorAdminId, "admin", type)
        inbox.get("items").values().map { it.get("senderId").asString() } shouldContain acting.toString()
        inboxOf(neighbour, "member", type).get("total").asLong() shouldBe 0L
    }

    @Test
    fun `should put a declined invitation in the inviting admin's inbox`() {
        val member = newMember()
        val invitation =
            mockMvc
                .post("/api/v1/members/$member/ground-admin/invite") {
                    header("Authorization", bearer(sectorAdminId, "admin"))
                    contentType = MediaType.APPLICATION_JSON
                    content = "{}"
                }.andExpect { status { isOk() } }
                .andReturn()
        val applicationId = objectMapper.readTree(invitation.response.contentAsString).get("applicationId").asString()

        mockMvc
            .post("/api/v1/members/me/ground-admin/decline") {
                header("Authorization", bearer(member, "member"))
                contentType = MediaType.APPLICATION_JSON
                content = """{"applicationId": "$applicationId"}"""
            }.andExpect { status { isOk() } }

        jdbc.queryForList(
            "SELECT recipient_type || ':' || recipient_id FROM messages " +
                "WHERE type::text = 'ground_admin_invitation_declined' AND sender_id = ?",
            String::class.java,
            member,
        ) shouldBe listOf("admin:$sectorAdminId")
    }

    @Test
    fun `should end the role with status inactive when an admin approves the step-down`() {
        val member = newMember()
        stepDown(member)
        val since = groundAdminRow(member)["ground_admin_since"]

        act(sectorAdminId, "admin", stepDownMessageOf(sectorAdminId, member), "approve")
            .andExpect { status { isOk() } }

        val row = groundAdminRow(member)
        row["is_ground_admin"] shouldBe true
        row["ground_admin_since"] shouldBe since
        row["status"] shouldBe "inactive"
        mockMvc
            .get("/api/v1/members/me/ground-admin") {
                header("Authorization", bearer(member, "member"))
            }.andExpect {
                status { isOk() }
                content { string("") }
            }
    }

    @Test
    fun `should keep the role when an admin rejects the step-down`() {
        val member = newMember()
        stepDown(member)
        val before = groundAdminRow(member)
        val messageId = stepDownMessageOf(sectorAdminId, member)

        act(sectorAdminId, "admin", messageId, "reject").andExpect { status { isOk() } }

        groundAdminRow(member) shouldBe before
        messageStatus(messageId) shouldBe "actioned"
    }

    @Test
    fun `should answer 409 when another admin approves after the role ended`() {
        val member = newMember()
        stepDown(member)
        val first = stepDownMessageOf(sectorAdminId, member)
        val second = stepDownMessageOf(sectorChiefId, member)
        act(sectorAdminId, "admin", first, "approve").andExpect { status { isOk() } }
        val before = groundAdminRow(member)

        act(sectorChiefId, "admin", second, "approve").andExpect {
            status { isConflict() }
            jsonPath("$.error.code") { value("CONFLICT") }
        }

        groundAdminRow(member) shouldBe before
        messageStatus(second) shouldBe "unread"
        act(sectorChiefId, "admin", second, "reject").andExpect { status { isOk() } }
        groundAdminRow(member) shouldBe before
    }

    @ParameterizedTest
    @ValueSource(strings = ["ground_admin_application", "ground_admin_stepdown_request"])
    fun `should answer 403 and change nothing when a member holds the message`(type: String) {
        val neighbour = newMember()
        val acting = newMember()
        makeGroundAdmin(acting)
        val messageId = insertMemberMessage(type, neighbour, acting)
        val before = groundAdminRow(acting)

        listOf("approve", "reject").forEach { action ->
            act(neighbour, "member", messageId, action).andExpect {
                status { isForbidden() }
                jsonPath("$.error.code") { value("FORBIDDEN") }
            }
        }

        groundAdminRow(acting) shouldBe before
        messageStatus(messageId) shouldBe "unread"
    }

    @Test
    fun `should answer 409 and keep the new term when the request is older than the role`() {
        val member = newMember()
        stepDown(member)
        val messageId = stepDownMessageOf(sectorAdminId, member)
        jdbc.update("UPDATE members SET ground_admin_since = now() + interval '1 second' WHERE id = ?", member)
        val before = groundAdminRow(member)

        act(sectorAdminId, "admin", messageId, "approve").andExpect { status { isConflict() } }

        groundAdminRow(member) shouldBe before
        before["status"] shouldBe "active"
        messageStatus(messageId) shouldBe "unread"
    }

    @Test
    fun `should approve the application when an admin approves the message`() {
        val member = newMember()
        apply(member)
        val messageId = applicationMessageOf(sectorAdminId, member)

        act(sectorAdminId, "admin", messageId, "approve").andExpect { status { isOk() } }

        applicationRow(member)["status"] shouldBe "approved"
        applicationRow(member)["processed_by"] shouldBe sectorAdminId
        groundAdminRow(member)["is_ground_admin"] shouldBe true
        groundAdminRow(member)["status"] shouldBe "active"
        messagesTo(member).map { it["type"] } shouldBe listOf("ground_admin_approved")
        messageStatus(messageId) shouldBe "actioned"
    }

    @Test
    fun `should decline the application with the note as reason when an admin rejects the message`() {
        val member = newMember()
        apply(member)
        val messageId = applicationMessageOf(sectorAdminId, member)

        act(sectorAdminId, "admin", messageId, "reject", "Too few reports").andExpect { status { isOk() } }

        applicationRow(member)["status"] shouldBe "declined"
        groundAdminRow(member)["is_ground_admin"] shouldBe false
        val sent = messagesTo(member).single()
        sent["type"] shouldBe "ground_admin_declined"
        sent["body"].toString() shouldContain "Too few reports"
        messageStatus(messageId) shouldBe "actioned"
        apply(member)
    }

    @Test
    fun `should answer 409 and change nothing when another admin has decided`() {
        val member = newMember()
        apply(member)
        val first = applicationMessageOf(sectorAdminId, member)
        val second = applicationMessageOf(sectorChiefId, member)
        act(sectorAdminId, "admin", first, "approve").andExpect { status { isOk() } }
        val before = applicationState(member)

        listOf("approve", "reject").forEach { action ->
            act(sectorChiefId, "admin", second, action, "Too late").andExpect {
                status { isConflict() }
                jsonPath("$.error.code") { value("CONFLICT") }
            }
        }

        applicationState(member) shouldBe before
        messageStatus(second) shouldBe "unread"
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = ["   "])
    fun `should answer 400 and keep the application pending when the reject has no reason`(note: String?) {
        val member = newMember()
        apply(member)
        val messageId = applicationMessageOf(sectorAdminId, member)
        val before = applicationState(member)

        act(sectorAdminId, "admin", messageId, "reject", note).andExpect {
            status { isBadRequest() }
            jsonPath("$.error.code") { value("VALIDATION_ERROR") }
        }

        applicationState(member) shouldBe before
        applicationRow(member)["status"] shouldBe "pending"
        messageStatus(messageId) shouldBe "unread"
    }

    @Test
    fun `should answer 403 when the admin's area no longer holds the sector`() {
        val member = newMember()
        apply(member)
        val outsider = newAdmin(otherSectorUuid)
        val messageId = applicationMessageOf(sectorAdminId, member)
        jdbc.update("UPDATE messages SET recipient_id = ? WHERE id = ?", outsider, messageId)
        val before = applicationState(member)

        listOf("approve", "reject").forEach { action ->
            act(outsider, "admin", messageId, action, "Not mine").andExpect {
                status { isForbidden() }
                jsonPath("$.error.code") { value("FORBIDDEN") }
            }
        }

        applicationState(member) shouldBe before
        messageStatus(messageId) shouldBe "unread"
    }

    @Test
    fun `should answer 403 and keep the role when a step-down is approved from outside the area`() {
        val member = newMember()
        stepDown(member)
        val outsider = newAdmin(otherSectorUuid)
        val messageId = stepDownMessageOf(sectorAdminId, member)
        jdbc.update("UPDATE messages SET recipient_id = ? WHERE id = ?", outsider, messageId)
        val before = groundAdminRow(member) to messagesTo(member)

        act(outsider, "admin", messageId, "approve").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }

        (groundAdminRow(member) to messagesTo(member)) shouldBe before
        messageStatus(messageId) shouldBe "unread"
    }

    @Test
    fun `should answer 403 when the role has already ended and the approver is outside the area`() {
        val member = newMember()
        stepDown(member)
        val outsider = newAdmin(otherSectorUuid)
        val first = stepDownMessageOf(sectorAdminId, member)
        val second = stepDownMessageOf(sectorChiefId, member)
        act(sectorAdminId, "admin", first, "approve").andExpect { status { isOk() } }
        jdbc.update("UPDATE messages SET recipient_id = ? WHERE id = ?", outsider, second)
        val before = groundAdminRow(member)

        act(outsider, "admin", second, "approve").andExpect {
            status { isForbidden() }
            jsonPath("$.error.code") { value("FORBIDDEN") }
        }

        groundAdminRow(member) shouldBe before
        messageStatus(second) shouldBe "unread"
    }

    // ---------- requests ----------

    private fun act(
        id: UUID,
        role: String,
        messageId: UUID,
        action: String,
        note: String? = null,
    ) = mockMvc.post("/api/v1/messages/$messageId/action") {
        header("Authorization", bearer(id, role))
        contentType = MediaType.APPLICATION_JSON
        content = objectMapper.writeValueAsString(mapOf("action" to action, "note" to note))
    }

    private fun stepDownMessageOf(
        adminId: UUID,
        memberId: UUID,
    ): UUID = adminMessageOf(adminId, memberId, "ground_admin_stepdown_request")

    private fun applicationMessageOf(
        adminId: UUID,
        memberId: UUID,
    ): UUID = adminMessageOf(adminId, memberId, "ground_admin_application")

    private fun adminMessageOf(
        adminId: UUID,
        memberId: UUID,
        type: String,
    ): UUID {
        val message =
            inboxOf(adminId, "admin", type)
                .get("items")
                .values()
                .single { it.get("senderId").asString() == memberId.toString() }
        return UUID.fromString(message.get("id").asString())
    }

    private fun applicationRow(memberId: UUID): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT status::text AS status, processed_by FROM ground_admin_applications WHERE member_id = ?",
            memberId,
        )

    private fun messagesTo(memberId: UUID): List<Map<String, Any?>> =
        jdbc.queryForList("SELECT type::text AS type, body FROM messages WHERE recipient_id = ?", memberId)

    /** Every row a decision writes: the application, the member and the messages to the member. */
    private fun applicationState(memberId: UUID) = Triple(applicationRow(memberId), groundAdminRow(memberId), messagesTo(memberId))

    private fun groundAdminRow(memberId: UUID): Map<String, Any?> =
        jdbc.queryForMap(
            "SELECT is_ground_admin, ground_admin_status::text AS status, ground_admin_since FROM members WHERE id = ?",
            memberId,
        )

    private fun messageStatus(messageId: UUID): String? =
        jdbc.queryForObject("SELECT status::text FROM messages WHERE id = ?", String::class.java, messageId)

    private fun makeGroundAdmin(memberId: UUID) {
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            memberId,
        )
    }

    private fun insertMemberMessage(
        type: String,
        recipientId: UUID,
        actingId: UUID,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO messages (id, type, title, body, recipient_id, recipient_type, sender_id, sender_type, " +
                "related_entity_id, related_entity_type, action_type) " +
                "VALUES (?, ?::message_type, 'Old', 'Old row', ?, 'member', ?, 'member', ?, 'member', 'approve_reject')",
            id,
            type,
            recipientId,
            actingId,
            actingId,
        )
        return id
    }

    private fun bearer(
        id: UUID,
        role: String,
    ) = "Bearer ${jwtService.generateAccessToken(MemberId(id), role)}"

    private fun apply(memberId: UUID) {
        mockMvc
            .post("/api/v1/members/me/ground-admin/apply") {
                header("Authorization", bearer(memberId, "member"))
            }.andExpect { status { isOk() } }
    }

    private fun stepDown(memberId: UUID) {
        makeGroundAdmin(memberId)
        mockMvc
            .post("/api/v1/members/me/ground-admin/stepdown") {
                header("Authorization", bearer(memberId, "member"))
                contentType = MediaType.APPLICATION_JSON
                content = """{"reason": "Moving away"}"""
            }.andExpect { status { isOk() } }
    }

    private fun inboxOf(
        id: UUID,
        role: String,
        type: String,
    ): JsonNode {
        val result =
            mockMvc
                .get("/api/v1/messages?type=$type") {
                    header("Authorization", bearer(id, role))
                }.andExpect { status { isOk() } }
                .andReturn()
        return objectMapper.readTree(result.response.contentAsString)
    }

    // ---------- set-up ----------

    private fun newMember(): UUID {
        val id = UUID.randomUUID()
        memberRepository.save(
            Member(
                id = MemberId(id),
                sectorId = SectorId(sectorUuid),
                email = "ga-flow-$id@test.example.com",
                emailHash = "hash-$id",
                passwordHash = "hash",
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Flow",
                surname = "Member",
                address = "1 Test Street",
                registrationLocation = GeoPoint(27.9833, -26.1367),
            ),
        )
        members.add(id)
        return id
    }

    private fun newAdmin(
        sectorId: UUID,
        deleted: Boolean = false,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO admins (id, sector_id, email, password_hash, display_name, role, deleted_at) " +
                "VALUES (?, ?, ?, 'hash', 'Flow Admin', 'sector_admin'::admin_role, ?)",
            id,
            sectorId,
            "ga-flow-$id@test.example.com",
            if (deleted) Timestamp.from(startedAt) else null,
        )
        admins.add(id)
        return id
    }
}
