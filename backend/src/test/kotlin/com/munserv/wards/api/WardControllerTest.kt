package com.munserv.wards.api

import com.munserv.TestContainersConfig
import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.repository.AdminRepository
import com.munserv.auth.service.JwtService
import com.munserv.pod.api.PodIdResolver
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.PodId
import com.munserv.shared.types.WardId
import com.munserv.wards.domain.Ward
import com.munserv.wards.service.WardService
import com.ninjasquad.springmockk.MockkBean
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Instant
import java.util.UUID

@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WardControllerTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtService: JwtService

    @MockkBean
    private lateinit var wardService: WardService

    @MockkBean
    private lateinit var podIdResolver: PodIdResolver

    @MockkBean
    private lateinit var adminRepository: AdminRepository

    @BeforeEach
    fun stubAccountStatus() {
        every { adminRepository.isDeleted(any()) } returns false
    }

    private val testPodId = PodId(UUID.fromString("550e8400-e29b-41d4-a716-446655440000"))
    private val testAdminId = AdminId.fromString("550e8400-e29b-41d4-a716-446655440020")
    private val testWardId = WardId.fromString("550e8400-e29b-41d4-a716-446655440030")
    private val fixedInstant = Instant.parse("2026-01-23T10:00:00Z")
    private lateinit var token: String

    @BeforeEach
    fun setup() {
        token = jwtService.generateAccessToken(MemberId(testAdminId.value), "admin")
        every { podIdResolver.resolvePodId(testAdminId) } returns testPodId
    }

    private fun callerIs(role: AdminRole) {
        val admin =
            Admin(
                id = testAdminId,
                podId = if (role == AdminRole.WARD_CHIEF) null else testPodId,
                wardId = if (role == AdminRole.WARD_CHIEF) testWardId else null,
                email = "caller@example.com",
                displayName = "Caller",
                role = role,
                createdAt = fixedInstant,
                updatedAt = fixedInstant,
            )
        every { adminRepository.findById(testAdminId) } returns admin
    }

    @Test
    fun `should return 200 with wards when caller is pod admin`() {
        callerIs(AdminRole.POD_ADMIN)
        every { wardService.listForPod(testPodId) } returns
            listOf(Ward(id = testWardId, podId = testPodId, name = "Test Ward North"))

        mockMvc
            .get("/api/v1/pod/wards") {
                header("Authorization", "Bearer $token")
                accept = MediaType.APPLICATION_JSON
            }.andExpect {
                status { isOk() }
                content { contentType(MediaType.APPLICATION_JSON) }
                jsonPath("$.items.length()") { value(1) }
                jsonPath("$.items[0].id") { value(testWardId.value.toString()) }
                jsonPath("$.items[0].name") { value("Test Ward North") }
                jsonPath("$.items[0].podId") { doesNotExist() }
            }

        verify(exactly = 1) { wardService.listForPod(testPodId) }
    }

    @Test
    fun `should return 200 when caller is pod chief`() {
        callerIs(AdminRole.POD_CHIEF)
        every { wardService.listForPod(testPodId) } returns
            listOf(Ward(id = testWardId, podId = testPodId, name = "Test Ward North"))

        mockMvc
            .get("/api/v1/pod/wards") {
                header("Authorization", "Bearer $token")
            }.andExpect {
                status { isOk() }
                jsonPath("$.items[0].name") { value("Test Ward North") }
            }
    }

    @Test
    fun `should return empty items when pod has no wards`() {
        callerIs(AdminRole.POD_ADMIN)
        every { wardService.listForPod(testPodId) } returns emptyList()

        mockMvc
            .get("/api/v1/pod/wards") {
                header("Authorization", "Bearer $token")
            }.andExpect {
                status { isOk() }
                jsonPath("$.items") { isArray() }
                jsonPath("$.items.length()") { value(0) }
            }
    }

    @Test
    fun `should return 403 when caller is ward chief`() {
        callerIs(AdminRole.WARD_CHIEF)

        mockMvc
            .get("/api/v1/pod/wards") {
                header("Authorization", "Bearer $token")
            }.andExpect {
                status { isForbidden() }
            }

        verify(exactly = 0) { wardService.listForPod(any()) }
    }

    @Test
    fun `should return 401 when no token is sent`() {
        mockMvc
            .get("/api/v1/pod/wards")
            .andExpect {
                status { isUnauthorized() }
            }

        verify(exactly = 0) { wardService.listForPod(any()) }
    }

    @Test
    fun `should return 401 when caller has no pod`() {
        callerIs(AdminRole.POD_ADMIN)
        every { podIdResolver.resolvePodId(testAdminId) } returns null

        mockMvc
            .get("/api/v1/pod/wards") {
                header("Authorization", "Bearer $token")
            }.andExpect {
                status { isUnauthorized() }
                jsonPath("$.code") { value("unauthorized") }
            }

        verify(exactly = 0) { wardService.listForPod(any()) }
    }
}
