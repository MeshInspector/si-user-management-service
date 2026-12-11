package com.adalisk.services.auth

import io.micronaut.security.utils.SecurityService
import jakarta.inject.Singleton
import java.util.UUID

/**
 * Just a wrapper around SecurityService to provide a more convenient way to access user information.
 * IMPORTANT: DO NOT USE THIS CLASS IN CONTROLLERS OR SERVICES THAT ARE IN CUSTOM COROUTINES CONTEXTS
 */
@Singleton
open class UserSecurityContext(private val securityService: SecurityService) {

    open fun isPublicAccess(): Boolean {
        val authentication = securityService.authentication.orElseThrow {
            IllegalStateException("User is not authenticated")
        }
        return authentication.attributes[IS_PUBLIC_ACCESS] as? Boolean ?: false
    }

    open fun getCurrentUserUid(): UUID? {
        val authentication = securityService.authentication.orElseThrow {
            IllegalStateException("User is not authenticated")
        }
        return authentication.attributes[USER_UID_ATTR] as? UUID
    }

    open fun getAccountUid(): UUID {
        val authentication = securityService.authentication.orElseThrow {
            IllegalAccessException("User is not authenticated")
        }
        return authentication.attributes[ACCOUNT_UID_ATTR] as UUID
    }

    open fun hasRootPermission(): Boolean {
        val authentication = securityService.authentication.orElseThrow {
            IllegalAccessException("User is not authenticated")
        }
        return authentication.roles.contains(Permission.ROOT_ADMIN)
    }

    open fun isAuthenticatedRootAdmin(): Boolean =
        securityService.authentication.map { it.roles.contains(Permission.ROOT_ADMIN) }.orElse(false)

    open fun isRegionRestricted(): Boolean =
        securityService.authentication
            .map { (it.attributes[REGION_RESTRICTED_ACCESS_ATTR] as? Boolean ?: false) && it.roles.contains(Permission.ROOT_ADMIN) }
            .orElse(false)

    open fun hasPermission(permission: String): Boolean {
        val authentication = securityService.authentication.orElseThrow {
            IllegalStateException("User is not authenticated")
        }
        return authentication.roles.contains(permission)
    }

    open fun getPublicToken(): String {
        val authentication = securityService.authentication.orElseThrow {
            IllegalStateException("User is not authenticated")
        }
        return authentication.attributes[PUBLIC_TOKEN_ATTR] as? String
            ?: throw IllegalStateException("No public token found in authentication context")
    }
}
