package com.adalisk.services.service

import com.adalisk.services.util.withIoAndMdc
import io.micronaut.context.annotation.Property
import jakarta.inject.Singleton
import jakarta.ws.rs.NotFoundException
import org.keycloak.admin.client.Keycloak
import org.keycloak.admin.client.resource.UsersResource
import org.slf4j.LoggerFactory
import java.util.UUID

@Singleton
open class KeycloakAdminWrapper(
    private val keycloak: Keycloak?,
    @Property(name = "keycloak.realm", defaultValue = "main") private val realm: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open suspend fun deleteUser(uid: UUID) {
        users(uid, "delete") { users ->
            users.delete(uid.toString()).use { response ->
                when (response.status) {
                    204 -> log.info("Deleted user {} from Keycloak", uid)
                    404 -> log.info("User {} is not in Keycloak, nothing to delete", uid)
                    else -> error("Keycloak returned ${response.status} deleting $uid: ${response.readEntity(String::class.java)}")
                }
            }
        }
    }

    open suspend fun setUserEnabled(uid: UUID, enabled: Boolean) {
        users(uid, "status change") { users ->
            val user = users.get(uid.toString())
            val representation = try {
                user.toRepresentation()
            } catch (e: NotFoundException) {
                log.info("User {} is not in Keycloak, nothing to {}", uid, if (enabled) "enable" else "disable")
                return@users
            }
            if (representation.isEnabled == enabled) {
                return@users
            }
            representation.isEnabled = enabled
            user.update(representation)
            log.info("{} user {} in Keycloak", if (enabled) "Enabled" else "Disabled", uid)
        }
    }

    private suspend fun users(uid: UUID, action: String, block: (UsersResource) -> Unit) = withIoAndMdc {
        if (keycloak == null) {
            log.debug("Keycloak is not configured in this environment, skipping the {} of {}", action, uid)
            return@withIoAndMdc
        }
        block(keycloak.realm(realm).users())
    }
}
