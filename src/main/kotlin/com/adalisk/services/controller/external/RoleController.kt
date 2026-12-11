package com.adalisk.services.controller.external

import com.adalisk.services.auth.Permission.ACCOUNT_ADMIN
import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RolePermissionsDto
import com.adalisk.services.dto.RoleStatusUpdateDto
import com.adalisk.services.dto.RoleUsersDto
import com.adalisk.services.dto.RoleWithTemplateDto
import com.adalisk.services.service.RoleService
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
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.swagger.v3.oas.annotations.tags.Tag
import java.util.UUID

@Controller("/v1/roles")
@PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
@OpenAPIGroup("public", "private")
@Tag(name = "Roles")
open class RoleController(
    private val roleService: RoleService,
    private val userService: UserService
) {

    @Produces(APPLICATION_JSON)
    @Get("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun getRoleByUid(@PathVariable uid: UUID): RoleDto {
        return roleService.getRoleByUid(uid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}/with-template")
    @Status(HttpStatus.OK)
    open suspend fun getRoleWithTemplate(@PathVariable uid: UUID): RoleWithTemplateDto {
        return roleService.getRoleWithTemplate(uid)
    }

    @Produces(APPLICATION_JSON)
    @Post("/")
    @Status(HttpStatus.OK)
    open suspend fun createRole(@Body role: RoleDto): RoleDto {
        return roleService.createRole(role)
    }

    @Delete("/{uid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun deleteRole(@PathVariable uid: UUID) {
        roleService.deleteRole(uid)
    }

    @Produces(APPLICATION_JSON)
    @Put("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updateRole(@PathVariable uid: UUID, @Body role: RoleDto): RoleDto {
        return roleService.updateRole(uid, role)
    }

    @Post("/{roleUid}/permissions/{permissionUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun assignPermissionToRole(
        @PathVariable roleUid: UUID,
        @PathVariable permissionUid: UUID
    ) {
        roleService.assignPermissionToRole(roleUid, permissionUid)
    }

    @Delete("/{roleUid}/permissions/{permissionUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun unassignPermissionFromRole(
        @PathVariable roleUid: UUID,
        @PathVariable permissionUid: UUID
    ) {
        roleService.unassignPermissionFromRole(roleUid, permissionUid)
    }

    @Produces(APPLICATION_JSON)
    @Patch("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updateRoleStatus(
        @PathVariable uid: UUID,
        @Body update: RoleStatusUpdateDto
    ): RoleDto {
        return roleService.updateStatus(uid, update.enabled)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{roleUid}/users")
    @Status(HttpStatus.OK)
    open suspend fun getRoleUsers(@PathVariable roleUid: UUID): RoleUsersDto {
        return roleService.getRoleUsers(roleUid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{roleUid}/permissions")
    @Status(HttpStatus.OK)
    open suspend fun getRolePermissions(@PathVariable roleUid: UUID): RolePermissionsDto {
        return roleService.getRolePermissions(roleUid)
    }

    @Post("/{roleUid}/users/{userUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun assignRoleToUser(
        @PathVariable roleUid: UUID,
        @PathVariable userUid: UUID
    ) {
        userService.assignRoleToUser(userUid, roleUid)
    }

    @Delete("/{roleUid}/users/{userUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun unassignRoleFromUser(
        @PathVariable roleUid: UUID,
        @PathVariable userUid: UUID
    ) {
        userService.unassignRoleFromUser(userUid, roleUid)
    }
}
