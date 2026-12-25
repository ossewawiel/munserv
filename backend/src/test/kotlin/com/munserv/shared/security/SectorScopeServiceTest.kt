package com.munserv.shared.security

import com.munserv.admin.domain.Admin
import com.munserv.admin.domain.AdminRole
import com.munserv.admin.repository.AdminRepository
import com.munserv.sectors.domain.Sector
import com.munserv.sectors.service.SectorService
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.GeoPoint
import com.munserv.shared.types.PodId
import com.munserv.shared.types.SectorId
import com.munserv.shared.types.WardId
import com.munserv.support.domain.SupportGrantId
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.time.Instant

class SectorScopeServiceTest {
    private val adminRepository: AdminRepository = mockk()
    private val sectorService: SectorService = mockk()
    private val service = SectorScopeService(adminRepository, sectorService)

    private val sectorId = SectorId.generate()
    private val otherSectorId = SectorId.generate()
    private val wardId = WardId.generate()
    private val adminId = AdminId.generate()
    private val actor = AdminActor.Administrator(adminId)

    private fun admin(
        role: AdminRole,
        sectorId: SectorId? = null,
        wardId: WardId? = null,
    ) = Admin(
        id = adminId,
        wardId = wardId,
        sectorId = sectorId,
        email = "a@example.com",
        displayName = "A",
        role = role,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    )

    private fun sectorIn(ward: WardId?) =
        Sector(
            id = sectorId,
            podId = PodId.generate(),
            name = "S",
            center = GeoPoint(-26.0, 28.0),
            wardId = ward,
        )

    @Test
    fun `should allow a sector role when the sector is its own`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.SECTOR_ADMIN, sectorId = sectorId)

        service.mayActIn(actor, sectorId) shouldBe true
    }

    @Test
    fun `should refuse a sector role when the sector is another`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.SECTOR_CHIEF, sectorId = sectorId)

        service.mayActIn(actor, otherSectorId) shouldBe false
    }

    @Test
    fun `should allow a ward role when the sector is in its ward`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.WARD_ADMIN, wardId = wardId)
        every { sectorService.findById(sectorId) } returns sectorIn(wardId)

        service.mayActIn(actor, sectorId) shouldBe true
    }

    @Test
    fun `should refuse a ward role when the sector is in another ward`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.WARD_CHIEF, wardId = wardId)
        every { sectorService.findById(sectorId) } returns sectorIn(WardId.generate())

        service.mayActIn(actor, sectorId) shouldBe false
    }

    @Test
    fun `should refuse a ward role when the sector is in no ward`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.WARD_ADMIN, wardId = wardId)
        every { sectorService.findById(sectorId) } returns sectorIn(null)

        service.mayActIn(actor, sectorId) shouldBe false
    }

    @Test
    fun `should refuse a ward role when the sector is unknown`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.WARD_ADMIN, wardId = wardId)
        every { sectorService.findById(sectorId) } returns null

        service.mayActIn(actor, sectorId) shouldBe false
    }

    @Test
    fun `should allow a pod role in every sector`() {
        every { adminRepository.findById(adminId) } returns admin(AdminRole.POD_ADMIN)

        service.mayActIn(actor, sectorId) shouldBe true
    }

    @Test
    fun `should allow a support grant in every sector`() {
        service.mayActIn(AdminActor.SupportGrant(SupportGrantId.generate()), sectorId) shouldBe true
    }

    @Test
    fun `should refuse an administrator the repository does not know`() {
        every { adminRepository.findById(adminId) } returns null

        service.mayActIn(actor, sectorId) shouldBe false
    }
}
