package com.munserv.photos.api

import com.jayway.jsonpath.JsonPath
import com.munserv.TestContainersConfig
import com.munserv.admin.domain.AdminRole
import com.munserv.auth.domain.Member
import com.munserv.auth.repository.MemberRepository
import com.munserv.auth.service.JwtService
import com.munserv.photos.jpegWithExif
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.support.SeedPodGrantLock
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.multipart
import java.math.RoundingMode
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** The photo check goes to admins and support grants only, and the place of a photo to nobody. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
@ResourceLock(SeedPodGrantLock.KEY)
class PhotoCheckVisibilityTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var jwtService: JwtService

    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var supportGrantRepository: SupportGrantRepository

    private val createdPhotos = mutableListOf<UUID>()
    private val createdMembers = mutableListOf<UUID>()
    private var createdGrantId: SupportGrantId? = null

    companion object {
        private val ISSUE_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440100")
        private val REPORTER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440010")
        private val SECTOR_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440001")
        private val POD_CHIEF_ID = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031")
        private val POD_ID = PodId.fromString("550e8400-e29b-41d4-a716-446655440000")

        // Puts the photo latitude well inside its third decimal, so those digits survive the EXIF rounding
        private const val OVER_A_KILOMETRE_IN_DEGREES = 0.0094
        private const val MINUTES_BEFORE_UPLOAD = 90
        private val CAMERA_OFFSET = ZoneOffset.ofHours(5)
        private val EXIF_TIME = DateTimeFormatter.ofPattern("uuuu:MM:dd HH:mm:ss")
        private val uploadDir: Path = Files.createTempDirectory("photo-check-uploads")

        @JvmStatic
        @DynamicPropertySource
        fun storage(registry: DynamicPropertyRegistry) {
            registry.add("storage.local.upload-dir") { uploadDir.toString() }
        }
    }

    @AfterEach
    fun cleanUp() {
        createdPhotos.forEach { jdbc.update("DELETE FROM issue_photos WHERE id = ?", it) }
        createdPhotos.clear()
        createdMembers.forEach { memberRepository.delete(MemberId(it)) }
        createdMembers.clear()
        SeedPodGrantLock.revokeIfActive(supportGrantRepository, createdGrantId)
        createdGrantId = null
    }

    private fun memberToken(id: UUID) = jwtService.generateAccessToken(MemberId(id), "member")

    private fun adminToken() = jwtService.generateAccessToken(MemberId(POD_CHIEF_ID.value), "admin")

    private fun grantToken(): String {
        val grant =
            supportGrantRepository.save(
                SupportGrant.create(
                    id = SupportGrantId.generate(),
                    podId = POD_ID,
                    grantedRole = AdminRole.SECTOR_ADMIN,
                    purpose = "Investigate the photo check in sector 1",
                    grantedBy = POD_CHIEF_ID,
                    grantedAt = Instant.now(),
                ),
            )
        createdGrantId = grant.id
        return jwtService.generateAccessToken(
            MemberId(grant.id.value),
            grant.grantedRole.toDbValue(),
            JwtService.SCOPE_SUPPORT_GRANT,
        )
    }

    private fun newMember(): UUID {
        val id = UUID.randomUUID()
        memberRepository.save(
            Member(
                id = MemberId(id),
                sectorId = SectorId(SECTOR_ID),
                email = "photo-check-$id@test.example.com",
                emailHash = "hash-$id",
                passwordHash = null,
                phoneHash = null,
                pinHash = null,
                phone = "+27821234567",
                firstName = "Other",
                surname = "Member",
                address = "1 Test Street",
                registrationLocation = GeoPoint(-26.1367, 27.9833),
            ),
        )
        createdMembers.add(id)
        return id
    }

    private fun issuePlace(): Pair<Double, Double> =
        requireNotNull(
            jdbc.queryForObject(
                "SELECT ST_Y(location::geometry), ST_X(location::geometry) FROM issues WHERE id = ?",
                { row, _ -> row.getDouble(1) to row.getDouble(2) },
                ISSUE_ID,
            ),
        )

    private fun photoLatitude() = issuePlace().first + OVER_A_KILOMETRE_IN_DEGREES

    /** A photo taken over 1 km north of the issue, sent by the reporter, with a camera time if [takenAt] is given. */
    private fun upload(takenAt: Instant? = null): ResultActionsDsl {
        val content =
            jpegWithExif(
                80,
                40,
                takenAt = takenAt?.atOffset(CAMERA_OFFSET)?.format(EXIF_TIME),
                offset = takenAt?.let { CAMERA_OFFSET.id },
                latitude = photoLatitude(),
                longitude = issuePlace().second,
            )
        val result =
            mockMvc.multipart("/api/v1/issues/$ISSUE_ID/photos") {
                file(MockMultipartFile("file", "photo.jpg", "image/jpeg", content))
                header("Authorization", "Bearer ${memberToken(REPORTER_ID)}")
            }
        val body =
            result
                .andExpect { status { isCreated() } }
                .andReturn()
                .response.contentAsString
        createdPhotos += UUID.fromString(JsonPath.read<String>(body, "$.id"))
        return result
    }

    private fun list(token: String): ResultActionsDsl =
        mockMvc.get("/api/v1/issues/$ISSUE_ID/photos") {
            header("Authorization", "Bearer $token")
        }

    /** No body carries the digits of the photo latitude, under any name. */
    private fun assertNoPlace(result: ResultActionsDsl) {
        val digits = photoLatitude().toBigDecimal().setScale(3, RoundingMode.DOWN).toPlainString()
        result.andReturn().response.contentAsString shouldNotContain digits
    }

    private fun assertNoCheck(result: ResultActionsDsl) {
        assertNoPlace(result)
        val body = result.andReturn().response.contentAsString
        listOf("\"check\"", "takenLocation", "latitude", "longitude", "distanceMeters").forEach { body shouldNotContain it }
    }

    @Test
    fun `should send the check when an admin or a support grant lists the photos`() {
        upload(takenAt = Instant.now().minus(Duration.ofMinutes(MINUTES_BEFORE_UPLOAD.toLong())))
        val timed = createdPhotos.last()
        upload()
        val untimed = createdPhotos.last()

        listOf(adminToken(), grantToken()).forEach { token ->
            val result =
                list(token).andExpect {
                    status { isOk() }
                    jsonPath("$[?(@.id == '$timed')].check.place") { value("differs") }
                    jsonPath("$[?(@.id == '$timed')].check.time") { value("matches") }
                    jsonPath("$[?(@.id == '$timed')].check.distanceMeters") { isNotEmpty() }
                    jsonPath("$[?(@.id == '$timed')].check.minutesBeforeUpload") { value(MINUTES_BEFORE_UPLOAD) }
                    jsonPath("$[?(@.id == '$untimed')].check.time") { value("unknown") }
                    jsonPath("$[?(@.id == '$untimed')].check.minutesBeforeUpload") { isEmpty() }
                }
            assertNoPlace(result)
        }
    }

    @Test
    fun `should leave out the check when a member lists the photos`() {
        upload()
        val neighbour = newMember()
        val groundAdmin = newMember()
        jdbc.update(
            "UPDATE members SET is_ground_admin = true, ground_admin_status = 'active'::ground_admin_status, " +
                "ground_admin_since = now() WHERE id = ?",
            groundAdmin,
        )

        listOf(REPORTER_ID, neighbour, groundAdmin).forEach {
            assertNoCheck(list(memberToken(it)).andExpect { status { isOk() } })
        }
    }

    @Test
    fun `should leave out the check when a photo is uploaded`() {
        assertNoCheck(upload())
    }
}
