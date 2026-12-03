package com.munserv.shared.persistence

import com.munserv.TestContainersConfig
import com.munserv.issues.domain.IssueType
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestContainersConfig::class)
class DomainEnumSchemaTest {
    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private fun enumValues(type: String): List<String> =
        jdbc.queryForList("SELECT unnest(enum_range(NULL::$type))::text", String::class.java).filterNotNull()

    @Test
    fun `should match IssueType when reading issue_type enum`() {
        enumValues("issue_type") shouldContainExactlyInAnyOrder IssueType.entries.map { it.toApiString() }
    }

    @Test
    fun `should hold the four member statuses when reading member_status enum`() {
        enumValues("member_status") shouldContainExactlyInAnyOrder
            listOf("pending_approval", "active", "suspended", "deleted")
    }

    @Test
    fun `should keep active as the members status default`() {
        val default =
            jdbc.queryForObject(
                "SELECT column_default FROM information_schema.columns " +
                    "WHERE table_name = 'members' AND column_name = 'status'",
                String::class.java,
            )
        requireNotNull(default) shouldContain "active"
    }
}
