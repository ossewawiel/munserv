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

@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CorsDefaultConfigurationTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Test
    fun `should send no allow-origin header when no origins are configured`() {
        val response =
            mockMvc
                .options("/api/v1/auth/register") {
                    header(HttpHeaders.ORIGIN, "http://localhost:3000")
                    header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                }.andReturn()
                .response

        response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN) shouldBe null
    }
}
