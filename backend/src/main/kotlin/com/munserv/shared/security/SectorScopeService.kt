package com.munserv.shared.security

import com.munserv.admin.domain.AdminLevel
import com.munserv.admin.repository.AdminRepository
import com.munserv.sectors.service.SectorService
import com.munserv.shared.types.SectorId
import org.springframework.stereotype.Service

/**
 * Answers whether an admin side actor may act on things that belong to a sector.
 */
@Service
class SectorScopeService(
    private val adminRepository: AdminRepository,
    private val sectorService: SectorService,
) {
    fun mayActIn(
        actor: AdminActor,
        sectorId: SectorId,
    ): Boolean =
        when (actor) {
            is AdminActor.SupportGrant -> true
            is AdminActor.Administrator -> mayAdministratorActIn(actor, sectorId)
        }

    private fun mayAdministratorActIn(
        actor: AdminActor.Administrator,
        sectorId: SectorId,
    ): Boolean {
        val admin = adminRepository.findById(actor.id) ?: return false
        return when (admin.level) {
            AdminLevel.SECTOR -> admin.sectorId == sectorId

            AdminLevel.WARD -> admin.wardId != null && admin.wardId == sectorService.findById(sectorId)?.wardId

            // A deployment holds one pod (#58).
            AdminLevel.POD -> true
        }
    }
}
