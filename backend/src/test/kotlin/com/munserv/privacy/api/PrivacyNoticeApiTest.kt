package com.munserv.privacy.api

import com.munserv.TestContainersConfig
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestContainersConfig::class)
class PrivacyNoticeApiTest {
    @Autowired
    private lateinit var mockMvc: MockMvc

    private fun assertNotice(
        url: String,
        language: String,
        word: String,
    ) {
        mockMvc.get(url).andExpect {
            status { isOk() }
            jsonPath("$.version") { value("placeholder-1") }
            jsonPath("$.language") { value(language) }
            jsonPath("$.title") { value(org.hamcrest.Matchers.containsString(word)) }
            jsonPath("$.sections.length()") { value(1) }
            jsonPath("$.sections[0].heading") { isNotEmpty() }
            jsonPath("$.sections[0].text") { value(org.hamcrest.Matchers.containsString(word)) }
        }
    }

    @Test
    fun `should answer in each language without a login`() {
        assertNotice("/api/v1/privacy-notice?language=en", "en", "placeholder")
        assertNotice("/api/v1/privacy-notice?language=af", "af", "plekhouer")
        assertNotice("/api/v1/privacy-notice?language=zu", "zu", "isibambi ndawo")
    }

    @Test
    fun `should answer in English when no language is asked`() {
        assertNotice("/api/v1/privacy-notice", "en", "placeholder")
    }

    @Test
    fun `should answer 400 with VALIDATION_ERROR when the language is not shipped`() {
        listOf("fr", "EN", "").forEach { language ->
            mockMvc.get("/api/v1/privacy-notice?language=$language").andExpect {
                status { isBadRequest() }
                jsonPath("$.error.code") { value("VALIDATION_ERROR") }
                jsonPath("$.error.message") { isNotEmpty() }
            }
        }
    }

    @Test
    fun `should keep every other method and path closed without a login`() {
        mockMvc.post("/api/v1/privacy-notice").andExpect { status { isUnauthorized() } }
        mockMvc.get("/api/v1/privacy-notice/other").andExpect { status { isUnauthorized() } }
    }
}
