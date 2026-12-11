package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.dto.PermissionStatusUpdateDto
import com.adalisk.services.dto.PermissionsListDto
import com.adalisk.services.service.PermissionService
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
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/permissions")
@PermissionsAllowed(ROOT_ADMIN)
@OpenAPIGroup("private")
@Tag(name = "Permissions")
open class PermissionController(
    private val permissionService: PermissionService
) {

    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Get("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun getPermissionByUid(@PathVariable uid: UUID): PermissionDto {
        return permissionService.getPermissionByUid(uid)
    }

    @Produces(APPLICATION_JSON)
    @Post("/")
    @Status(HttpStatus.OK)
    open suspend fun createPermission(@Body permission: PermissionDto): PermissionDto {
        return permissionService.createPermission(permission)
    }

    @Delete("/{uid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun deletePermission(@PathVariable uid: UUID) {
        permissionService.deletePermission(uid)
    }

    @Produces(APPLICATION_JSON)
    @Put("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updatePermission(@PathVariable uid: UUID, @Body permission: PermissionDto): PermissionDto {
        return permissionService.updatePermission(uid, permission)
    }

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    open suspend fun getAllPermissions(): PermissionsListDto {
        return PermissionsListDto(permissionService.getAllPermissions())
    }

    @Produces(APPLICATION_JSON)
    @Patch("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updatePermissionStatus(
        @PathVariable uid: UUID,
        @Body update: PermissionStatusUpdateDto
    ): PermissionDto {
        return permissionService.updateStatus(uid, update.enabled)
    }
}
