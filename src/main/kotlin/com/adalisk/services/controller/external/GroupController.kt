package com.adalisk.services.controller.external

import com.adalisk.services.auth.Permission.ACCOUNT_ADMIN
import com.adalisk.services.auth.Permission.CASES_READ
import com.adalisk.services.auth.Permission.CASES_WRITE
import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.GroupUidsRequestDto
import com.adalisk.services.dto.GroupRolesDto
import com.adalisk.services.dto.GroupStatusUpdateDto
import com.adalisk.services.dto.GroupUsersDto
import com.adalisk.services.dto.GroupsListResponse
import com.adalisk.services.dto.ListResponse
import com.adalisk.services.service.GroupService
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
import jakarta.validation.Valid
import java.util.UUID

@Controller("/v1/groups")
@PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN)
@OpenAPIGroup("public", "private")
@Tag(name = "Groups")
open class GroupController(
    private val groupService: GroupService
) {

    @Produces(APPLICATION_JSON)
    @Post("/by-uids")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(CASES_READ, CASES_WRITE, ROOT_ADMIN)
    open suspend fun getGroupsByUids(@Body @Valid request: GroupUidsRequestDto): ListResponse<GroupDto> {
        return GroupsListResponse(groupService.getGroupsByUids(request.uids))
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun getGroupByUid(@PathVariable uid: UUID): GroupDto {
        return groupService.getGroupByUid(uid)
    }

    @Produces(APPLICATION_JSON)
    @Post("/")
    @Status(HttpStatus.OK)
    open suspend fun createGroup(@Body group: GroupDto): GroupDto {
        return groupService.createGroup(group)
    }

    @Delete("/{uid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun deleteGroup(@PathVariable uid: UUID) {
        groupService.deleteGroup(uid)
    }

    @Produces(APPLICATION_JSON)
    @Put("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updateGroup(@PathVariable uid: UUID, @Body group: GroupDto): GroupDto {
        return groupService.updateGroup(uid, group)
    }

    @Post("/{groupUid}/roles/{roleUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun assignRoleToGroup(
        @PathVariable groupUid: UUID,
        @PathVariable roleUid: UUID
    ) {
        groupService.assignRoleToGroup(groupUid, roleUid)
    }

    @Delete("/{groupUid}/roles/{roleUid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun unassignRoleFromGroup(
        @PathVariable groupUid: UUID,
        @PathVariable roleUid: UUID
    ) {
        groupService.unassignRoleFromGroup(groupUid, roleUid)
    }

    @Produces(APPLICATION_JSON)
    @Patch("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updateGroupStatus(
        @PathVariable uid: UUID,
        @Body update: GroupStatusUpdateDto
    ): GroupDto {
        return groupService.updateStatus(uid, update.enabled)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}/users")
    @Status(HttpStatus.OK)
    open suspend fun getGroupUsers(@PathVariable uid: UUID): GroupUsersDto {
        return groupService.getGroupUsers(uid)
    }

    @Produces(APPLICATION_JSON)
    @Get("/{uid}/roles")
    @Status(HttpStatus.OK)
    open suspend fun getGroupRoles(@PathVariable uid: UUID): GroupRolesDto {
        return groupService.getGroupRoles(uid)
    }
}
