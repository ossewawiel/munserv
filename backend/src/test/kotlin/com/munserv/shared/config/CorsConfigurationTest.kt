package com.munserv.shared.config

import com.munserv.TestContainersConfig
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.http.HttpHeaders
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.options

@SpringBootTest(properties = ["munserv.cors.allowed-origin-patterns=http://portal.pod.example:*"])
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsConfigurationTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `should allow a preflight when the origin matches a configured pattern`() {
        val response =
            mockMvc
                .options("/api/v1/auth/register") {
                    header(HttpHeaders.ORIGIN, "http://portal.pod.example:3000")
                    header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                }.andReturn()
                .response

        response.status shouldBe 200
        response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN) shouldBe "http://portal.pod.example:3000"
    }

    @Test
    fun `should refuse a preflight when the origin matches no configured pattern`() {
        val response =
            mockMvc
                .options("/api/v1/auth/register") {
                    header(HttpHeaders.ORIGIN, "http://79.6.23.52:3000")
                    header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                }.andReturn()
                .response

        response.status shouldBe 403
        response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN) shouldBe null
    }
}
