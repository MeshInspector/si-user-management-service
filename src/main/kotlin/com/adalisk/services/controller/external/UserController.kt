package com.adalisk.services.controller.external

import com.adalisk.services.auth.Permission.ACCOUNT_ADMIN
import com.adalisk.services.auth.Permission.CASES_READ
import com.adalisk.services.auth.Permission.CASES_WRITE
import com.adalisk.services.auth.Permission.MANAGE_SUB_ACCOUNTS
import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.ListResponse
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.dto.UserGroupsDto
import com.adalisk.services.dto.UserRolesDto
import com.adalisk.services.dto.UserStatusUpdateDto
import com.adalisk.services.dto.UserUidsRequestDto
import com.adalisk.services.dto.UserSummaryDto
import com.adalisk.services.dto.UsersListResponse
import com.adalisk.services.service.AccountService
import com.adalisk.services.service.UserService
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Patch
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_AUTHENTICATED
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/users")
@OpenAPIGroup("public", "private")
@Tag(name = "Users")
open class UserController(
    val userService: UserService,
    val accountService: AccountService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Put("/{uid}")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun updateUser(@PathVariable uid: UUID, @Body user: UpdateUserDto): UserDto {
        return userService.updateUser(uid, user)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun getUserByUid(@PathVariable uid: UUID): UserDto {
        return userService.getUserByUid(uid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/by-email/account")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    @Operation(
        summary = "Get the account of a user by the user's email",
        description = "The user must belong to the caller's account or to one of its sub-accounts, otherwise 403.",
    )
    open suspend fun getAccountByUserEmail(@QueryValue email: String): AccountDto {
        return accountService.getAccountByUserEmail(email)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}/roles")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun getUserRoles(@PathVariable uid: UUID): UserRolesDto {
        return userService.getUserRoles(uid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}/groups")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun getUserGroups(@PathVariable uid: UUID): UserGroupsDto {
        return userService.getUserGroups(uid)
    }

    @Patch("/{uid}")
    @Produces(APPLICATION_JSON)
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun updateUserStatus(
        @PathVariable uid: UUID,
        @Body update: UserStatusUpdateDto,
    ): UserDto {
        return userService.updateStatus(uid, update.enabled)
    }

    @Delete("/{uid}")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN, MANAGE_SUB_ACCOUNTS)
    open suspend fun deleteUser(@PathVariable uid: UUID) {
        userService.deleteUser(uid)
    }

    @Post("/{userUid}/roles/{roleUid}")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun assignRoleToUser(
        @PathVariable userUid: UUID,
        @PathVariable roleUid: UUID
    ) {
        userService.assignRoleToUser(userUid, roleUid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{userUid}/permissions")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun getUserEffectivePermissions(@PathVariable userUid: String): UserEffectivePermissionsDto {
        return userService.getUserEffectivePermissionsSecured(
            userUid = UUID.fromString(userUid)
        )
    }

    @Delete("/{userUid}/roles/{roleUid}")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun unassignRoleFromUser(
        @PathVariable userUid: UUID,
        @PathVariable roleUid: UUID
    ) {
        userService.unassignRoleFromUser(userUid, roleUid)
    }

    @Post("/{userUid}/groups/{groupUid}")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun addUserToGroup(
        @PathVariable userUid: UUID,
        @PathVariable groupUid: UUID
    ) {
        userService.addUserToGroup(userUid, groupUid)
    }

    @Delete("/{userUid}/groups/{groupUid}")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
    open suspend fun removeUserFromGroup(
        @PathVariable userUid: UUID,
        @PathVariable groupUid: UUID
    ) {
        userService.removeUserFromGroup(userUid, groupUid)
    }

    @Produces(APPLICATION_JSON)
    @Post("/by-uids")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(CASES_READ, CASES_WRITE, ROOT_ADMIN)
    open suspend fun getUsersByUids(@Body @Valid request: UserUidsRequestDto): ListResponse<UserSummaryDto> {
        log.info("Fetching users by UIDs, count: ${request.uids.size}")
        val users = userService.getUsersByUids(request.uids)
        return UsersListResponse(users)
    }
}
