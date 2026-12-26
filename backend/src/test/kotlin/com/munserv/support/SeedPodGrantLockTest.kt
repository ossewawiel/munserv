package com.munserv.support

import com.munserv.admin.domain.AdminRole
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.PodId
import com.munserv.support.domain.SupportGrant
import com.munserv.support.domain.SupportGrantId
import com.munserv.support.domain.SupportGrantStatus
import com.munserv.support.repository.SupportGrantRepository
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.ResourceLock
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider
import org.springframework.core.type.filter.AnnotationTypeFilter
import java.time.Instant

class SeedPodGrantLockTest {
    private val repository: SupportGrantRepository = mockk()

    private val springTestClassesHoldingGrantRepository: List<Class<*>> by lazy {
        val scanner = ClassPathScanningCandidateComponentProvider(false)
        scanner.addIncludeFilter(AnnotationTypeFilter(SpringBootTest::class.java))
        scanner.addIncludeFilter(AnnotationTypeFilter(DataJpaTest::class.java))
        scanner
            .findCandidateComponents("com.munserv")
            .map { Class.forName(requireNotNull(it.beanClassName)) }
            .filter { type -> type.declaredFields.any { it.type == SupportGrantRepository::class.java } }
    }

    private fun activeGrant(): SupportGrant =
        SupportGrant.create(
            id = SupportGrantId.generate(),
            podId = PodId.fromString("550e8400-e29b-41d4-a716-446655440000"),
            grantedRole = AdminRole.POD_ADMIN,
            purpose = "Investigate duplicate issue reports in sector 3",
            grantedBy = AdminId.fromString("550e8400-e29b-41d4-a716-446655440031"),
            grantedAt = Instant.now(),
        )

    @Test
    fun `should find every Spring test class that holds a support grant repository`() {
        springTestClassesHoldingGrantRepository.map { it.simpleName } shouldContainAll
            listOf(
                "SupportGrantAccessRevocationTest",
                "SupportGrantSelfControllerTest",
                "SupportAccessRoleAuthorizationTest",
                "GroundAdminEndpointsAccessTest",
                "IssueAdminEndpointsAccessTest",
                "JpaSupportGrantRepositoryTest",
            )
    }

    @Test
    fun `should lock the seed pod grant in every Spring test class that holds a support grant repository`() {
        springTestClassesHoldingGrantRepository.forEach { type ->
            withClue("${type.name} must declare @ResourceLock(SeedPodGrantLock.KEY)") {
                type
                    .getAnnotationsByType(ResourceLock::class.java)
                    .any { it.value == SeedPodGrantLock.KEY } shouldBe true
            }
        }
    }

    @Test
    fun `should leave a revoked grant untouched when revokeIfActive runs`() {
        val revoked = activeGrant().revoked(Instant.now(), null)
        every { repository.findById(revoked.id) } returns revoked

        SeedPodGrantLock.revokeIfActive(repository, revoked.id)

        verify(exactly = 0) { repository.save(any()) }
    }

    @Test
    fun `should save an active grant once as revoked when revokeIfActive runs`() {
        val active = activeGrant()
        val saved = slot<SupportGrant>()
        every { repository.findById(active.id) } returns active
        every { repository.save(capture(saved)) } answers { saved.captured }

        SeedPodGrantLock.revokeIfActive(repository, active.id)

        verify(exactly = 1) { repository.save(any()) }
        saved.captured.status shouldBe SupportGrantStatus.REVOKED
    }
}
