package com.munserv.shared.config

import com.munserv.TestContainersConfig
import com.munserv.auth.service.JwtService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.security.Keys
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.UUID

/**
 * A client must be able to tell "not signed in" (401) from "not allowed" (403).
 * [UnauthenticatedEntryPoint] is what makes that true across every endpoint
 * guarded by `.authenticated()` or `.hasRole()` in [SecurityConfig].
 */
@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityConfigTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtService: JwtService

    // The secret the app signs with, to hand-craft a token whose expiry is already in the past.
    @Value("\${munserv.jwt.secret}")
    private lateinit var secret: String

    @Test
    fun `should answer 401 with the standard body when no token is sent`() {
        mockMvc
            .get("/api/v1/members/me")
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
                jsonPath("$.error.message") { value("Authentication required") }
            }
    }

    @Test
    fun `should answer 401 when the token is expired`() {
        val key = Keys.hmacShaKeyFor(secret.toByteArray())
        val expiredToken =
            Jwts
                .builder()
                .subject("550e8400-e29b-41d4-a716-446655440010")
                .claim("role", "member")
                .claim("type", "ACCESS")
                .issuedAt(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(Instant.now().minus(30, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact()

        mockMvc
            .get("/api/v1/members/me") {
                header("Authorization", "Bearer $expiredToken")
            }.andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
                jsonPath("$.error.message") { value("Authentication required") }
            }
    }

    @Test
    fun `should answer 401 when the token is signed with the old built-in secret`() {
        val oldKey = Keys.hmacShaKeyFor("default-secret-key-that-is-at-least-256-bits-long-for-hs256".toByteArray())
        val token =
            Jwts
                .builder()
                .subject("550e8400-e29b-41d4-a716-446655440010")
                .claim("role", "member")
                .claim("type", "ACCESS")
                .issuedAt(Date.from(Instant.now()))
                .expiration(Date.from(Instant.now().plus(10, ChronoUnit.MINUTES)))
                .signWith(oldKey)
                .compact()

        mockMvc
            .get("/api/v1/members/me") {
                header("Authorization", "Bearer $token")
            }.andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
            }
    }

    @Test
    fun `should answer 403 when the role is not allowed`() {
        val memberId = MemberId.fromString("550e8400-e29b-41d4-a716-446655440010")
        val memberToken = jwtService.generateAccessToken(memberId, "member")

        mockMvc
            .get("/api/v1/admin/dashboard") {
                header("Authorization", "Bearer $memberToken")
            }.andExpect {
                status { isForbidden() }
            }
    }

    @Test
    fun `should answer 401 for GET pod settings when no token is sent`() {
        // /api/v1/pod/** is guarded only by @RequireRole at the controller; without an
        // .authenticated() matcher here, the role aspect's AccessDeniedException would be
        // resolved by GlobalExceptionHandler as a 403 before Spring Security's own
        // ExceptionTranslationFilter (and so the entry point) ever saw it.
        mockMvc
            .get("/api/v1/pod/settings")
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
                jsonPath("$.error.message") { value("Authentication required") }
            }
    }

    @Test
    fun `should answer 403 for GET pod settings with a ward admin token`() {
        // Ward Admin test account seeded by V030__add_ward_role_test_accounts.sql.
        val wardAdminId = AdminId.fromString("550e8400-e29b-41d4-a716-446655440034")
        val wardAdminToken = jwtService.generateAccessToken(MemberId(wardAdminId.value), "ward_admin")

        mockMvc
            .get("/api/v1/pod/settings") {
                header("Authorization", "Bearer $wardAdminToken")
            }.andExpect {
                status { isForbidden() }
            }
    }

    @Test
    fun `expired token result should not be valid`() {
        // Sanity check documenting the contract JwtAuthenticationFilter relies on:
        // an expired token must not produce an authentication, so the entry point fires.
        val key = Keys.hmacShaKeyFor(secret.toByteArray())
        val expiredToken =
            Jwts
                .builder()
                .subject("550e8400-e29b-41d4-a716-446655440010")
                .claim("role", "member")
                .claim("type", "ACCESS")
                .issuedAt(Date.from(Instant.now().minus(1, ChronoUnit.HOURS)))
                .expiration(Date.from(Instant.now().minus(30, ChronoUnit.MINUTES)))
                .signWith(key)
                .compact()

        jwtService.validateToken(expiredToken).isValid shouldBe false
    }

    @Test
    fun `should answer 401 for DELETE photo when no token is sent`() {
        mockMvc
            .delete("/api/v1/photos/${UUID.randomUUID()}")
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
            }
    }

    @Test
    fun `should answer 401 for GET messages when no token is sent`() {
        mockMvc
            .get("/api/v1/messages")
            .andExpect {
                status { isUnauthorized() }
                jsonPath("$.error.code") { value("UNAUTHENTICATED") }
            }
    }

    @Test
    fun `should answer 401 for an unmapped path when no token is sent`() {
        mockMvc
            .get("/api/v1/does-not-exist")
            .andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `should answer 401 for GET sector ground admins when no token is sent`() {
        mockMvc
            .get("/api/v1/sectors/${UUID.randomUUID()}/ground-admins")
            .andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `should keep health reachable without a token`() {
        val status =
            mockMvc
                .get("/actuator/health/liveness")
                .andReturn()
                .response.status
        (status != 401 && status != 403) shouldBe true
    }

    @Test
    fun `should keep api docs reachable without a token`() {
        val status =
            mockMvc
                .get("/v3/api-docs")
                .andReturn()
                .response.status
        (status != 401 && status != 403) shouldBe true
    }

    @Test
    fun `should keep sectors reachable without a token`() {
        val status =
            mockMvc
                .get("/api/v1/sectors")
                .andReturn()
                .response.status
        (status != 401 && status != 403) shouldBe true
    }

    @Test
    fun `should keep member login reachable without a token`() {
        // A wrong password is refused by the login handler, not by the chain's entry point.
        val body =
            mockMvc
                .post("/api/v1/auth/member/login") {
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"email":"nobody@example.com","password":"wrong-password"}"""
                }.andReturn()
                .response.contentAsString
        body.contains("UNAUTHENTICATED") shouldBe false
    }
}
