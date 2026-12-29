package com.munserv.photos.repository

import com.munserv.TestContainersConfig
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles

@SpringBootTest
@Import(TestContainersConfig::class)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhotoFileNamesMigrationTest {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Test
    fun `should hold the file names of a photo that existed before`() {
        val row =
            jdbc.queryForMap(
                "SELECT file_name, thumbnail_file_name FROM issue_photos WHERE id = '550e8400-e29b-41d4-a716-446655440200'",
            )

        row["file_name"] shouldBe "pothole-1.jpg"
        row["thumbnail_file_name"] shouldBe "pothole-1-thumb.jpg"
    }

    @Test
    fun `should hold no link in any row`() {
        val links =
            jdbc.queryForObject(
                "SELECT count(*) FROM issue_photos WHERE file_name LIKE '%/%' OR thumbnail_file_name LIKE '%/%'",
                Int::class.java,
            )

        links shouldBe 0
    }
}
