package com.munserv.shared.security

import com.drew.imaging.ImageMetadataReader
import com.drew.metadata.Metadata
import com.drew.metadata.exif.ExifDirectoryBase
import com.drew.metadata.exif.ExifIFD0Directory
import com.drew.metadata.exif.ExifSubIFDDirectory
import com.drew.metadata.exif.GpsDirectory
import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.config.TestEmailConfig
import com.munserv.shared.types.MemberId
import io.kotest.assertions.assertSoftly
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

private const val API = "/api/v1"
private const val PHONE_MODEL = "Exit Phone 11"

/** Open to a caller without a token. A route that is not here must answer 401. */
private val PUBLIC =
    mapOf(
        "POST /auth/admin/login" to "an administrator has no token yet",
        "POST /auth/member/login" to "a member has no token yet",
        "POST /auth/login" to "a member has no token yet",
        "POST /auth/refresh" to "the access token has expired; the refresh token is the proof",
        "POST /auth/register" to "a newcomer has no account yet",
        "POST /auth/register/web" to "a newcomer has no account yet",
        "POST /auth/verify-otp" to "a newcomer has no account yet",
        "POST /auth/complete-registration" to "a newcomer has no account yet",
        "POST /auth/password-reset" to "a person who forgot the password has no token",
        "POST /auth/password-reset/confirm" to "the token in the email is the proof",
        "GET /auth/check-phone" to "the app asks whether to log in or to register",
        "GET /sectors" to "a newcomer picks a sector",
        "GET /sectors/{id}" to "a newcomer picks a sector",
        "GET /privacy-notice" to "a person reads the notice before they have an account",
    )

/** Open to every member. A route that is neither here nor in [PUBLIC] must answer 403 to a plain member. */
private val OPEN_TO_MEMBERS =
    mapOf(
        "POST /auth/change-password" to "their own password",
        "POST /auth/logout" to "their own session",
        "GET /issues" to "every signed-in caller may read issues",
        "GET /issues/mine" to "their own reports",
        "GET /issues/map" to "every signed-in caller may read issues",
        "GET /issues/{id}" to "every signed-in caller may read issues",
        "GET /issues/{issueId}/photos" to "every signed-in caller may read issues",
        "GET /issues/{issueId}/verifications" to "every signed-in caller may read issues",
        "POST /issues" to "a member reports in their own sector",
        "POST /issues/{issueId}/photos" to "the reporter adds photos; another member gets 403, tested below",
        "DELETE /photos/{photoId}" to "the reporter deletes a photo; another member gets 403, tested below",
        "POST /issues/suggestion" to "a member asks for a suggestion for their own photo; nothing is stored",
        "POST /issues/{issueId}/verify" to "a ground admin is a member; a plain member gets 403, tested below",
        "GET /ai-helpers" to "every signed-in caller may ask which helpers are on",
        "GET /members/me" to "their own profile",
        "POST /members/me/consents" to "their own consent",
        "GET /members/me/notification-settings" to "their own settings",
        "PATCH /members/me/notification-settings" to "their own settings",
        "PUT /members/me/devices/{installationId}" to "their own phone",
        "DELETE /members/me/devices/{installationId}" to "their own phone",
        "GET /members/me/pending-verifications" to "their own list, empty for a plain member",
        "GET /members/me/ground-admin" to "their own status",
        "POST /members/me/ground-admin/apply" to "every member may apply",
        "POST /members/me/ground-admin/accept" to "the invitation they received",
        "POST /members/me/ground-admin/decline" to "the invitation they received",
        "POST /members/me/ground-admin/stepdown" to "their own role",
        "GET /messages" to "their own messages",
        "GET /messages/{id}" to "their own messages",
        "PATCH /messages/{id}/read" to "their own messages",
        "POST /messages/{id}/action" to "their own messages",
    )

/**
 * In a list above or below, but not in the contract yet: the code and this proof never share a branch, so the list goes
 * first. Take a route out once its story has merged.
 */
private val ANNOUNCED =
    setOf(
        "POST /members/me/consents", // #450
        "GET /issues/map", // #472
        "POST /auth/password-reset", // #497
        "POST /auth/password-reset/confirm", // #497
        "POST /admin/members/{id}/suspend", // #499
        "POST /admin/members/{id}/reinstate", // #499
        "GET /members/me/notification-settings", // #500
        "PATCH /members/me/notification-settings", // #500
        "PUT /members/me/devices/{installationId}", // #501
        "DELETE /members/me/devices/{installationId}", // #501
    )

/** For every administrator, and not checked for the sector here. */
private val OPEN_TO_ADMINISTRATORS =
    mapOf(
        "GET /admin/onboarding/status" to "their own account",
        "POST /admin/onboarding/change-password" to "their own account",
        "POST /admin/onboarding/complete-profile" to "their own account",
        "GET /admin/dashboard" to "its area belongs to milestone M9",
        "GET /admin/reports/heat" to "its area belongs to milestone M10",
    )

/** Who may make a call that the administrator of another sector may not. */
private enum class Insider { ADMINISTRATOR, POD_CHIEF, REPORTER, GROUND_ADMIN }

/** A call on rows of the other sector. [ids] fill the path in order; `{name}` in [body] stands for a row too. */
private class SectorCall(
    vararg val ids: String,
    val body: String = "{}",
    val role: String = "sector_admin",
    val insider: Insider = Insider.ADMINISTRATOR,
)

/** Every operation that reads or changes one sector's members, administrators, settings, issues or photos. */
private val ON_ONE_SECTOR =
    mapOf(
        "GET /admin/members" to SectorCall(),
        "GET /admin/members/pending-count" to SectorCall(),
        "POST /admin/members/{id}/approve" to SectorCall("candidate"),
        "DELETE /admin/members/{id}" to SectorCall("candidate"),
        "POST /admin/members/{id}/suspend" to SectorCall("reporter", body = """{"reason":"checking"}"""),
        "POST /admin/members/{id}/reinstate" to SectorCall("suspended"),
        "GET /admins" to SectorCall(role = "sector_chief"),
        "POST /admins" to
            SectorCall(
                body = """{"email":"new-{sector}@example.com","displayName":"New","role":"sector_admin","sectorId":"{sector}"}""",
                role = "sector_chief",
            ),
        "GET /admins/{id}" to SectorCall("administrator", role = "sector_chief"),
        "PATCH /admins/{id}" to SectorCall("administrator", body = """{"displayName":"Changed"}""", role = "sector_chief"),
        "DELETE /admins/{id}" to SectorCall("administrator", role = "sector_chief"),
        "GET /sectors/{sectorId}/settings" to SectorCall("sector", role = "sector_chief"),
        "PATCH /sectors/{sectorId}/settings" to
            SectorCall("sector", body = """{"minimumGroundAdmins":9}""", role = "sector_chief"),
        "GET /pod/dashboard/sectors/{sectorId}" to SectorCall("sector", role = "sector_chief", insider = Insider.POD_CHIEF),
        "GET /sectors/{sectorId}/ground-admins" to SectorCall("sector"),
        "POST /members/{memberId}/ground-admin/invite" to SectorCall("reporter"),
        "DELETE /members/{memberId}/ground-admin/invite/{applicationId}" to SectorCall("invited", "invitation"),
        "POST /members/{memberId}/ground-admin/approve" to
            SectorCall("applicant", body = """{"applicationId":"{application}"}"""),
        "POST /members/{memberId}/ground-admin/decline" to
            SectorCall("applicant", body = """{"applicationId":"{application}","reason":"not now"}"""),
        "POST /members/{memberId}/ground-admin/revoke" to SectorCall("groundAdmin", body = """{"reason":"checking"}"""),
        "PATCH /members/{memberId}/ground-admin/status" to SectorCall("groundAdmin", body = """{"status":"on_hold"}"""),
        "POST /messages/{id}/action" to SectorCall("message", body = """{"action":"approve"}"""),
        "POST /issues" to
            SectorCall(
                body = """{"type":"pothole","sectorId":"{sector}","latitude":-26.13,"longitude":28.02}""",
                insider = Insider.REPORTER,
            ),
        "PATCH /issues/{id}/state" to SectorCall("issue", body = """{"state":"confirmed"}"""),
        "POST /issues/{issueId}/override-state" to
            SectorCall("issue", body = """{"state":"confirmed"}""", role = "sector_chief"),
        "POST /issues/{issueId}/request-verification" to SectorCall("issue", body = """{"type":"existence"}"""),
        "POST /issues/{issueId}/verify" to
            SectorCall(
                "issueToVerify",
                body = """{"verificationId":"{verification}","result":"confirmed"}""",
                insider = Insider.GROUND_ADMIN,
            ),
        "POST /issues/{issueId}/photos" to SectorCall("issue"),
        "DELETE /photos/{photoId}" to SectorCall("photo"),
    )

/**
 * Proves exit M1-1 of specs/requirements/v1.md.
 * The upload folder below gives this class a Spring context, and so a database, of its own: no row needs cleaning up.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class, TestEmailConfig::class)
class AccessMatrixExitTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    companion object {
        private val POD: UUID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000")
        private val SECTOR: UUID = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
        private val OTHER_SECTOR: UUID = UUID.fromString("550e8400-e29b-41d4-a716-446655440002")

        @JvmStatic
        @DynamicPropertySource
        fun storage(registry: DynamicPropertyRegistry) {
            val folder = Files.createTempDirectory("access-matrix-uploads")
            registry.add("storage.local.upload-dir") { folder.toString() }
        }
    }

    // ---------- the contract ----------

    /** One operation of the contract, with a [sampleBody] that passes validation, so that only access can refuse it. */
    private class Operation(
        val method: HttpMethod,
        val path: String,
        val requiredQuery: List<String>,
        val fileParts: List<String>,
        val sampleBody: String,
    ) {
        val name = "$method ${path.removePrefix(API)}"
    }

    private fun operationsOfTheContract(): List<Operation> {
        val contract = objectMapper.readTree(Path.of("..", "specs", "contracts", "openapi.json").toFile())
        return contract.get("paths").properties().flatMap { (path, item) ->
            item
                .properties()
                .filter { (key, _) -> HttpMethod.valueOf(key.uppercase()) in HttpMethod.values() }
                .map { (key, operation) ->
                    val content = operation.at("/requestBody/content")
                    val schema = content.at("/application~1json/schema/\$ref").asString("")
                    Operation(
                        method = HttpMethod.valueOf(key.uppercase()),
                        path = path,
                        requiredQuery =
                            operation
                                .path("parameters")
                                .filter { it.path("in").asString("") == "query" && it.path("required").asBoolean(false) }
                                .map { it.get("name").asString() },
                        fileParts = content.at("/multipart~1form-data/schema/properties").properties().map { it.key },
                        sampleBody = if (schema.isEmpty()) "{}" else sampleOf(contract.at(schema.removePrefix("#"))),
                    )
                }
        }
    }

    private fun sampleOf(schema: JsonNode): String {
        val values =
            schema.path("properties").properties().associate { (name, property) ->
                val type = property.path("type").toString()
                name to
                    when {
                        property.has("enum") -> property.get("enum").get(0)
                        property.has("example") -> property.get("example")
                        "integer" in type || "number" in type -> 1
                        "boolean" in type -> true
                        else -> UUID.randomUUID().toString()
                    }
            }
        return objectMapper.writeValueAsString(values)
    }

    // ---------- calls ----------

    private fun tokenOf(
        id: UUID,
        role: String,
    ): String = jwtService.generateAccessToken(MemberId(id), role)

    /** Calls [operation] with [ids] in its path, in order. What is not given is a random id or the sample body. */
    private fun call(
        operation: Operation,
        token: String?,
        ids: List<UUID> = emptyList(),
        body: String = operation.sampleBody,
        query: UUID = UUID.randomUUID(),
    ): MockHttpServletResponse {
        val left = ids.iterator()
        val path = operation.path.replace(Regex("\\{\\w+}")) { (if (left.hasNext()) left.next() else UUID.randomUUID()).toString() }
        val request =
            if (operation.fileParts.isEmpty()) {
                MockMvcRequestBuilders.request(operation.method, path).contentType(MediaType.APPLICATION_JSON).content(body)
            } else {
                MockMvcRequestBuilders.multipart(operation.method, path).also { upload ->
                    operation.fileParts.forEach { upload.file(MockMultipartFile(it, "photo.jpg", "image/jpeg", phonePhoto())) }
                }
            }
        operation.requiredQuery.forEach { request.param(it, query.toString()) }
        token?.let { request.header("Authorization", "Bearer $it") }
        return mockMvc.perform(request).andReturn().response
    }

    private fun MockHttpServletResponse.errorCode(): String =
        if (contentAsString.isEmpty()) "" else objectMapper.readTree(contentAsString).at("/error/code").asString("")

    // ---------- rows ----------

    private fun insertMember(
        sectorId: UUID,
        status: String = "active",
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO members (id, sector_id, email, email_hash, must_change_password, phone, first_name, surname, " +
                "address, registration_location, status) VALUES (?, ?, ?, ?, false, '+27821234567', 'Exit', 'Member', " +
                "'1 Test Street', ST_SetSRID(ST_MakePoint(28.02, -26.13), 4326)::geography, ?::member_status)",
            id,
            sectorId,
            "$id@example.com",
            "hash-$id",
            status,
        )
        return id
    }

    private fun insertAdmin(
        role: String,
        sectorId: UUID? = null,
        podId: UUID? = null,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO admins (id, sector_id, pod_id, email, password_hash, display_name, role) " +
                "VALUES (?, ?, ?, ?, 'unused', 'Exit Admin', ?::admin_role)",
            id,
            sectorId,
            podId,
            "$id@example.com",
            role,
        )
        return id
    }

    private fun insertIssue(reporter: UUID): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO issues (id, sector_id, reporter_id, type, location) " +
                "VALUES (?, ?, ?, 'pothole', ST_SetSRID(ST_MakePoint(28.02, -26.13), 4326)::geography)",
            id,
            OTHER_SECTOR,
            reporter,
        )
        return id
    }

    private fun insertApplication(
        member: UUID,
        type: String,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO ground_admin_applications (id, member_id, sector_id, type) VALUES (?, ?, ?, ?)",
            id,
            member,
            OTHER_SECTOR,
            type,
        )
        return id
    }

    /** New rows in the other sector, by the names that [ON_ONE_SECTOR] uses. */
    private fun rowsOfTheOtherSector(): Map<String, UUID> {
        val reporter = insertMember(OTHER_SECTOR)
        val groundAdmin = insertMember(OTHER_SECTOR)
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active', ground_admin_since = now() WHERE id = ?",
            groundAdmin,
        )
        val applicant = insertMember(OTHER_SECTOR)
        val invited = insertMember(OTHER_SECTOR)
        val issue = insertIssue(reporter)
        val photo = UUID.randomUUID()
        jdbc.update("INSERT INTO issue_photos (id, issue_id, file_name, thumbnail_file_name) VALUES (?, ?, 'u', 't')", photo, issue)
        val issueToVerify = insertIssue(reporter)
        val verification = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO issue_verifications (id, issue_id, verification_type) VALUES (?, ?, 'existence')",
            verification,
            issueToVerify,
        )
        return mapOf(
            "sector" to OTHER_SECTOR,
            "candidate" to insertMember(OTHER_SECTOR, status = "pending_approval"),
            "administrator" to insertAdmin("sector_admin", OTHER_SECTOR),
            "suspended" to insertMember(OTHER_SECTOR, status = "suspended"),
            "reporter" to reporter,
            "groundAdmin" to groundAdmin,
            "applicant" to applicant,
            "application" to insertApplication(applicant, "application"),
            "invited" to invited,
            "invitation" to insertApplication(invited, "invitation"),
            "issue" to issue,
            "photo" to photo,
            "issueToVerify" to issueToVerify,
            "verification" to verification,
        )
    }

    /** A message of [holder] about the application, because each administrator acts on their own message. */
    private fun insertMessage(
        holder: UUID,
        rows: Map<String, UUID>,
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO messages (id, type, title, body, recipient_id, recipient_type, sender_id, sender_type, " +
                "related_entity_id, action_type) " +
                "VALUES (?, 'ground_admin_application', 't', 'b', ?, 'admin', ?, 'member', ?, 'approve_reject')",
            id,
            holder,
            rows.getValue("applicant"),
            rows.getValue("application"),
        )
        return id
    }

    // ---------- tests ----------

    @Test
    fun `should answer 401 to an anonymous call on every operation that is not on the public list`() {
        val operations = operationsOfTheContract()
        operations.map { it.name } shouldContainAll PUBLIC.keys - ANNOUNCED

        assertSoftly {
            operations.forEach { operation ->
                withClue("anonymous ${operation.name}") {
                    val response = call(operation, token = null)

                    if (operation.name in PUBLIC) {
                        response.errorCode() shouldNotBe "UNAUTHENTICATED"
                    } else {
                        response.status shouldBe 401
                        response.errorCode() shouldBe "UNAUTHENTICATED"
                    }
                }
            }
        }
    }

    @Test
    fun `should answer 403 to a plain member on every operation that is not open to members`() {
        val operations = operationsOfTheContract()
        operations.map { it.name } shouldContainAll OPEN_TO_MEMBERS.keys - ANNOUNCED
        val member = tokenOf(insertMember(SECTOR), "member")

        assertSoftly {
            operations.filterNot { it.name in PUBLIC || it.name in OPEN_TO_MEMBERS }.forEach { operation ->
                withClue("member ${operation.name}") { call(operation, member).status shouldBe 403 }
            }
        }
    }

    @Test
    fun `should answer 403 to a plain member on the issue and the photo of another member`() {
        val operations = operationsOfTheContract().associateBy { it.name }
        // Of the same sector, so that only the person can cause the refusal.
        val member = tokenOf(insertMember(OTHER_SECTOR), "member")

        assertSoftly {
            listOf("POST /issues/{issueId}/photos", "DELETE /photos/{photoId}", "POST /issues/{issueId}/verify").forEach { name ->
                withClue("another member $name") { callOnTheOtherSector(operations.getValue(name), member).status shouldBe 403 }
            }
        }
    }

    private fun callOnTheOtherSector(
        operation: Operation,
        token: String,
        rows: Map<String, UUID> = rowsOfTheOtherSector(),
    ): MockHttpServletResponse {
        val sectorCall = ON_ONE_SECTOR.getValue(operation.name)
        val body = rows.entries.fold(sectorCall.body) { text, (name, id) -> text.replace("{$name}", id.toString()) }
        return call(operation, token, sectorCall.ids.map { rows.getValue(it) }, body, query = OTHER_SECTOR)
    }

    @Test
    fun `should answer 403 to an administrator of another sector on every operation that acts on one sector`() {
        val operations = operationsOfTheContract()
        operations.map { it.name } shouldContainAll ON_ONE_SECTOR.keys + OPEN_TO_ADMINISTRATORS.keys - ANNOUNCED

        assertSoftly {
            operations.filter { it.name in ON_ONE_SECTOR }.forEach { operation ->
                val sectorCall = ON_ONE_SECTOR.getValue(operation.name)
                val rows = rowsOfTheOtherSector()

                withClue("administrator of another sector ${operation.name}") {
                    val outsider = insertAdmin(sectorCall.role, SECTOR)
                    val withMessage = rows + ("message" to insertMessage(outsider, rows))
                    callOnTheOtherSector(operation, tokenOf(outsider, "admin"), withMessage).status shouldBe 403
                }
                // The same call on the same rows, so that only the caller can have caused the refusal.
                withClue("insider ${operation.name}") {
                    val (insider, tokenRole) =
                        when (sectorCall.insider) {
                            Insider.ADMINISTRATOR -> insertAdmin(sectorCall.role, OTHER_SECTOR) to "admin"
                            Insider.POD_CHIEF -> insertAdmin("pod_chief", podId = POD) to "admin"
                            Insider.REPORTER -> rows.getValue("reporter") to "member"
                            Insider.GROUND_ADMIN -> rows.getValue("groundAdmin") to "member"
                        }
                    val withMessage = rows + ("message" to insertMessage(insider, rows))
                    callOnTheOtherSector(operation, tokenOf(insider, tokenRole), withMessage).status shouldBeInRange 200..299
                }
            }
            // The rest is for the pod: a new operation that is on no list must refuse a sector chief, or gets a line above.
            val listed = PUBLIC.keys + OPEN_TO_MEMBERS.keys + OPEN_TO_ADMINISTRATORS.keys + ON_ONE_SECTOR.keys
            val chief = tokenOf(insertAdmin("sector_chief", SECTOR), "admin")
            operations.filterNot { it.name in listed }.forEach { operation ->
                withClue("sector chief ${operation.name}") { call(operation, chief).status shouldBe 403 }
            }
        }
    }

    // ---------- EXIF ----------

    /** What a phone sends: a JPEG that hides its time, its place and the phone's model. */
    private fun phonePhoto(): ByteArray =
        jpegWithExif(
            width = 640,
            height = 480,
            orientation = 6,
            takenAt = "2026:12:28 09:15:00",
            offset = "+02:00",
            latitude = -26.138,
            longitude = 27.9845,
            model = PHONE_MODEL,
        )

    private fun metadataOf(bytes: ByteArray): Metadata = ImageMetadataReader.readMetadata(bytes.inputStream())

    @Test
    fun `should serve a photo and its thumbnail without the EXIF of the upload`() {
        val sent = metadataOf(phonePhoto())
        sent.getFirstDirectoryOfType(ExifIFD0Directory::class.java).getString(ExifDirectoryBase.TAG_MODEL) shouldBe PHONE_MODEL
        sent
            .getFirstDirectoryOfType(ExifSubIFDDirectory::class.java)
            .getString(ExifDirectoryBase.TAG_DATETIME_ORIGINAL) shouldBe "2026:12:28 09:15:00"
        sent.getFirstDirectoryOfType(GpsDirectory::class.java).geoLocation.shouldNotBeNull()
        val reporter = insertMember(OTHER_SECTOR)
        val upload = operationsOfTheContract().single { it.name == "POST /issues/{issueId}/photos" }

        val answer = call(upload, tokenOf(reporter, "member"), listOf(insertIssue(reporter)))

        answer.status shouldBe 201
        val photo = objectMapper.readTree(answer.contentAsString)
        assertSoftly {
            listOf("url", "thumbnailUrl").forEach { link ->
                withClue(link) {
                    val download = mockMvc.get(URI(photo.get(link).asString()).path).andReturn().response
                    download.status shouldBe 200
                    metadataOf(download.contentAsByteArray).getDirectoriesOfType(ExifDirectoryBase::class.java).shouldBeEmpty()
                    val raw = download.contentAsByteArray.toString(Charsets.ISO_8859_1)
                    raw shouldNotContain "Exif"
                    raw shouldNotContain PHONE_MODEL
                }
            }
        }
    }
}
