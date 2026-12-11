package com.adalisk.services.controller.external

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.UpdateCurrentUserDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.dto.UserGroupsDto
import com.adalisk.services.service.UserService
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Patch
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_AUTHENTICATED
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid

@Controller("/v1/users/current")
@OpenAPIGroup("public", "private")
@Tag(name = "Current User")
open class CurrentUserController(
    private val userService: UserService,
    private val userSecurityContext: UserSecurityContext,
) {

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    open suspend fun getCurrentUser(): UserDto {
        return userService.getUserByUid(
            userSecurityContext.getCurrentUserUid() ?: throw IllegalAccessException("Unauthenticated user has no UID in security context")
        )
    }

    @Produces(APPLICATION_JSON)
    @Patch("/")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    open suspend fun updateCurrentUser(@Body @Valid currentUserDto: UpdateCurrentUserDto): UserDto {
        return userService.updateCurrentUser(
            userSecurityContext.getCurrentUserUid() ?: throw IllegalAccessException("Unauthenticated user has no UID in security context"),
            currentUserDto
        )
    }

    @Produces(APPLICATION_JSON)
    @Get("/permissions")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    open suspend fun getCurrentUserEffectivePermissions(): UserEffectivePermissionsDto {
        val isPublicAccess = userSecurityContext.isPublicAccess()
        val userUid = if (isPublicAccess) null else userSecurityContext.getCurrentUserUid() ?: throw IllegalAccessException("Unauthenticated user has no UID in security context")
        val publicToken = if (isPublicAccess) userSecurityContext.getPublicToken() else null
        return userService.getUserEffectivePermissions(userUid = userUid, publicToken = publicToken)
    }

    @Produces(APPLICATION_JSON)
    @Get("/groups")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    open suspend fun getCurrentUserGroups(): UserGroupsDto {
        return userService.getUserGroups(
            userSecurityContext.getCurrentUserUid() ?: throw IllegalAccessException("Unauthenticated user has no UID in security context")
        )
    }
}
