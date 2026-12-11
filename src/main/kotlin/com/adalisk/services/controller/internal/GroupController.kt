package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.GroupsWithRolesListDto
import com.adalisk.services.service.GroupService
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.swagger.v3.oas.annotations.tags.Tag

@Controller("/v1/groups")
@PermissionsAllowed(ROOT_ADMIN)
@OpenAPIGroup("private")
@Tag(name = "Groups")
open class GroupController(
    private val groupService: GroupService
) {

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    open suspend fun getGroupsList(): GroupsWithRolesListDto {
        return groupService.getGroupListWithRolesAndAccount()
    }
}
