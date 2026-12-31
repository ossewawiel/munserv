package com.munserv.shared.security

import com.munserv.admin.repository.AdminRepository
import com.munserv.auth.domain.MemberStatus
import com.munserv.auth.repository.MemberRepository
import com.munserv.shared.api.ErrorBody
import com.munserv.shared.api.ErrorCodes
import com.munserv.shared.api.ErrorResponse
import com.munserv.shared.types.AdminId
import com.munserv.shared.types.MemberId
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Refuses the access token of a deleted member or administrator with `401 ACCOUNT_DELETED`, by
 * which a client knows that it must remove what it stored, and that of a suspended member with
 * `403 ACCOUNT_SUSPENDED`, because a new login does not help. The status is read on every request,
 * so the first call after a change meets it. The super user and support grants have no account of
 * their own and pass through. A login or a refresh is answered by its body alone.
 */
@Component
class AccountStatusFilter(
    private val memberRepository: MemberRepository,
    private val adminRepository: AdminRepository,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    private enum class Refusal(
        val status: HttpStatus,
        val code: String,
        val message: String,
    ) {
        DELETED(HttpStatus.UNAUTHORIZED, ErrorCodes.ACCOUNT_DELETED, "This account has been deleted"),
        SUSPENDED(HttpStatus.FORBIDDEN, ErrorCodes.ACCOUNT_SUSPENDED, "This account is suspended"),
    }

    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.requestURI.removePrefix(request.contextPath) in BODY_AUTHENTICATED_PATHS

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        val refusal = refusalFor(SecurityContextHolder.getContext().authentication)
        if (refusal == null) {
            filterChain.doFilter(request, response)
        } else {
            SecurityContextHolder.clearContext()
            refuse(response, refusal)
        }
    }

    private fun refusalFor(authentication: Authentication?): Refusal? {
        val subject = authentication?.principal as? String ?: return null
        val accountId =
            try {
                UUID.fromString(subject)
            } catch (e: IllegalArgumentException) {
                return null
            }
        val authorities = authentication.authorities.map { it.authority }

        return when {
            MEMBER_AUTHORITY in authorities -> memberRefusal(MemberId(accountId))
            ADMIN_AUTHORITY in authorities -> Refusal.DELETED.takeIf { adminRepository.isDeleted(AdminId(accountId)) }
            else -> null
        }
    }

    private fun memberRefusal(memberId: MemberId): Refusal? =
        when (memberRepository.findStatusById(memberId)) {
            MemberStatus.Deleted -> Refusal.DELETED
            MemberStatus.Suspended -> Refusal.SUSPENDED
            MemberStatus.Active, MemberStatus.PendingApproval, null -> null
        }

    private fun refuse(
        response: HttpServletResponse,
        refusal: Refusal,
    ) {
        response.status = refusal.status.value()
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()

        objectMapper.writeValue(response.writer, ErrorResponse(ErrorBody(refusal.code, refusal.message)))
    }

    private companion object {
        const val MEMBER_AUTHORITY = "ROLE_MEMBER"
        const val ADMIN_AUTHORITY = "ROLE_ADMIN"
        val BODY_AUTHENTICATED_PATHS =
            setOf(
                "/api/v1/auth/refresh",
                "/api/v1/auth/login",
                "/api/v1/auth/member/login",
                "/api/v1/auth/admin/login",
            )
    }
}
