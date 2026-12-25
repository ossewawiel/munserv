package com.munserv.issues.repository

import com.munserv.TestContainersConfig
import com.munserv.issues.domain.IssueId
import com.munserv.issues.domain.IssueState
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.test.context.ActiveProfiles
import java.util.UUID

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestContainersConfig::class, JpaIssueRepositoryImpl::class)
class JpaIssueRepositoryTest {
    @Autowired
    private lateinit var repository: IssueRepository

    // Confirmed issue seeded by V008
    private val seededConfirmedId = IssueId(UUID.fromString("550e8400-e29b-41d4-a716-446655440101"))

    @Test
    fun `should return only issues in the given state when finding by state`() {
        // Act
        val issues = repository.findByState(IssueState.Confirmed)

        // Assert
        issues.map { it.id } shouldContain seededConfirmedId
        issues.map { it.state }.toSet() shouldBe setOf(IssueState.Confirmed)
    }
}
