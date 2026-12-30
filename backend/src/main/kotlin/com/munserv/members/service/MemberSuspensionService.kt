package com.munserv.members.service

import com.munserv.auth.domain.Member
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.shared.email.EmailService
import com.munserv.shared.security.AdminActor
import com.munserv.shared.security.SectorScopeService
import com.munserv.shared.types.MemberId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Stops a member at once and lets them back later, with an email both times.
 *
 * The email is sent last: when it cannot be sent, the exception rolls the change back.
 */
@Service
@Transactional
class MemberSuspensionService(
    private val memberRepository: MemberRepository,
    private val sectorScopeService: SectorScopeService,
    private val emailService: EmailService,
) {
    fun suspend(
        actor: AdminActor,
        memberId: MemberId,
        reason: String,
    ): SuspensionResult =
        onMember(actor, memberId, expected = MemberStatus.Active) { member ->
            val text = reason.trim()
            if (text.isEmpty() || text.length > MAX_REASON_LENGTH) {
                SuspensionResult.ValidationError("Reason must be 1 to $MAX_REASON_LENGTH characters")
            } else {
                val suspended = memberRepository.saveAndFlush(member.withStatus(MemberStatus.Suspended))
                emailService.sendSuspendedEmail(suspended.email, suspended.fullName, text)
                SuspensionResult.Success(suspended)
            }
        }

    fun reinstate(
        actor: AdminActor,
        memberId: MemberId,
    ): SuspensionResult =
        onMember(actor, memberId, expected = MemberStatus.Suspended) { member ->
            val reinstated = memberRepository.saveAndFlush(member.withStatus(MemberStatus.Active))
            emailService.sendReinstatedEmail(reinstated.email, reinstated.fullName)
            SuspensionResult.Success(reinstated)
        }

    /** Locks the member, then checks the area and the status, in this order. */
    private fun onMember(
        actor: AdminActor,
        memberId: MemberId,
        expected: MemberStatus,
        change: (Member) -> SuspensionResult,
    ): SuspensionResult {
        val member = memberRepository.findByIdForUpdate(memberId) ?: return SuspensionResult.MemberNotFound
        return when {
            !sectorScopeService.mayActIn(actor, member.sectorId) -> {
                SuspensionResult.Forbidden("Member is outside your area")
            }

            member.status != expected -> {
                SuspensionResult.InvalidStatus(current = member.status.toString(), expected = expected.toString())
            }

            else -> {
                change(member)
            }
        }
    }

    private companion object {
        const val MAX_REASON_LENGTH = 500
    }
}

sealed interface SuspensionResult {
    data class Success(
        val member: Member,
    ) : SuspensionResult

    data object MemberNotFound : SuspensionResult

    data class Forbidden(
        val message: String,
    ) : SuspensionResult

    data class InvalidStatus(
        val current: String,
        val expected: String,
    ) : SuspensionResult

    data class ValidationError(
        val message: String,
    ) : SuspensionResult
}
