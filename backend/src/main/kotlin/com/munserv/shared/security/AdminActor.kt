package com.munserv.shared.security

import com.munserv.shared.types.AdminId
import com.munserv.support.domain.SupportGrantId
import org.springframework.security.core.Authentication
import java.util.UUID

/**
 * Who acts on an issue from the admin side: a pod administrator, or a support grant that names a pod and no person.
 */
sealed interface AdminActor {
    data class Administrator(
        val id: AdminId,
    ) : AdminActor

    data class SupportGrant(
        val id: SupportGrantId,
    ) : AdminActor
}

private val ADMIN_AUTHORITIES = setOf("ROLE_ADMIN", JwtAuthenticationFilter.SUPPORT_GRANT_AUTHORITY)

/**
 * True for an administrator of any role and for a support grant.
 */
fun Authentication?.isAdmin(): Boolean = this?.authorities?.any { it.authority in ADMIN_AUTHORITIES } == true

/**
 * Map the request's authentication to an admin actor; null when unauthenticated or the subject is not a UUID.
 */
fun Authentication?.toAdminActor(): AdminActor? {
    val auth = this ?: return null
    val subject = auth.principal as? String ?: return null
    val id = runCatching { UUID.fromString(subject) }.getOrNull() ?: return null
    return if (auth.authorities.any { it.authority == JwtAuthenticationFilter.SUPPORT_GRANT_AUTHORITY }) {
        AdminActor.SupportGrant(SupportGrantId(id))
    } else {
        AdminActor.Administrator(AdminId(id))
    }
}
