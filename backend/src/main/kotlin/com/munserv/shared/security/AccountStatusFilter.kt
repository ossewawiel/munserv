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
import org.springframework.http.MediaType
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import tools.jackson.databind.ObjectMapper
import java.util.UUID

/**
 * Refuses the access token of a deleted member or administrator with `401 ACCOUNT_DELETED`, by
 * which a client knows that it must remove what it stored. The status is read on every request, so
 * the first call after a deletion fails. The super user and support grants have no account of
 * their own and pass through. A login or a refresh is answered by its body alone.
 */
@Component
class AccountStatusFilter(
    private val memberRepository: MemberRepository,
    private val adminRepository: AdminRepository,
    private val objectMapper: ObjectMapper,
) : OncePerRequestFilter() {
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        request.requestURI.removePrefix(request.contextPath) in BODY_AUTHENTICATED_PATHS

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        if (isDeletedAccount(SecurityContextHolder.getContext().authentication)) {
            SecurityContextHolder.clearContext()
            refuse(response)
        } else {
            filterChain.doFilter(request, response)
        }
    }

    private fun isDeletedAccount(authentication: Authentication?): Boolean {
        val subject = authentication?.principal as? String ?: return false
        val accountId =
            try {
                UUID.fromString(subject)
            } catch (e: IllegalArgumentException) {
                return false
            }
        val authorities = authentication.authorities.map { it.authority }

        return when {
            MEMBER_AUTHORITY in authorities -> memberRepository.findStatusById(MemberId(accountId)) == MemberStatus.Deleted
            ADMIN_AUTHORITY in authorities -> adminRepository.isDeleted(AdminId(accountId))
            else -> false
        }
    }

    private fun refuse(response: HttpServletResponse) {
        response.status = HttpServletResponse.SC_UNAUTHORIZED
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()

        val body = ErrorResponse(ErrorBody(ErrorCodes.ACCOUNT_DELETED, "This account has been deleted"))
        objectMapper.writeValue(response.writer, body)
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
