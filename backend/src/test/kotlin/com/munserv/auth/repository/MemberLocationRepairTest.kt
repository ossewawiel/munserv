package com.munserv.auth.repository

import com.munserv.TestContainersConfig
import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.MemberId
import com.munserv.shared.types.SectorId
import io.kotest.matchers.shouldBe
import jakarta.persistence.EntityManager
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.core.io.ClassPathResource
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.ActiveProfiles
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@SpringBootTest
@Import(TestContainersConfig::class)
@ActiveProfiles("test")
@Transactional
class MemberLocationRepairTest {
    @Autowired
    private lateinit var memberRepository: MemberRepository

    @Autowired
    private lateinit var entityManager: EntityManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val sectorId = SectorId.fromString("550e8400-e29b-41d4-a716-446655440001")

    @Test
    fun `should flip only the swapped point when the repair runs`() {
        // Arrange
        val swapped = saveMember("swapped@test.example.com")
        val good = saveMember("good@test.example.com")
        setPoint(swapped, x = -26.1367, y = 27.9833)
        setPoint(good, x = 27.9833, y = -26.1367)

        // Act
        runRepair()

        // Assert
        pointOf(swapped) shouldBe Pair(27.9833, -26.1367)
        pointOf(good) shouldBe Pair(27.9833, -26.1367)
    }

    @Test
    fun `should change nothing when the repair runs a second time`() {
        // Arrange
        val swapped = saveMember("swapped2@test.example.com")
        setPoint(swapped, x = -26.1367, y = 27.9833)
        runRepair()
        val afterFirst = pointOf(swapped)

        // Act
        runRepair()

        // Assert
        pointOf(swapped) shouldBe afterFirst
        afterFirst shouldBe Pair(27.9833, -26.1367)
    }

    private fun saveMember(email: String): MemberId {
        val member =
            Member(
                id = MemberId.generate(),
                sectorId = sectorId,
                email = email,
                emailHash = "hash-$email",
                passwordHash = null,
                mustChangePassword = true,
                phoneHash = null,
                pinHash = null,
                phone = "+27820000000",
                firstName = "Test",
                surname = "User",
                address = "123 Test Street",
                registrationLocation = GeoPoint(latitude = -26.1367, longitude = 27.9833),
                status = MemberStatus.Active,
                createdAt = Instant.now(),
                updatedAt = Instant.now(),
            )
        val saved = memberRepository.save(member)
        entityManager.flush()
        return saved.id
    }

    private fun setPoint(
        id: MemberId,
        x: Double,
        y: Double,
    ) {
        jdbc.update(
            "UPDATE members SET registration_location = ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography WHERE id = ?",
            x,
            y,
            id.value,
        )
    }

    private fun pointOf(id: MemberId): Pair<Double, Double> =
        jdbc.queryForObject(
            "SELECT ST_X(registration_location::geometry), ST_Y(registration_location::geometry) FROM members WHERE id = ?",
            { rs, _ -> Pair(rs.getDouble(1), rs.getDouble(2)) },
            id.value,
        ) ?: error("member row missing")

    private fun runRepair() {
        val sql = ClassPathResource("db/migration/V040__repair_member_locations.sql").getContentAsString(Charsets.UTF_8)
        jdbc.execute(sql)
    }
}
