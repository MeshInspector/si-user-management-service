package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.service.RoleService
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.Sort
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.*
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/roles")
@PermissionsAllowed(ROOT_ADMIN)
@OpenAPIGroup("private")
@Tag(name = "Roles")
open class RoleController(
    private val roleService: RoleService
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Post("/from-template/{templateUid}")
    @Status(HttpStatus.OK)
    open suspend fun createRoleFromTemplate(@PathVariable templateUid: UUID, @Body role: RoleDto): RoleDto {
        return roleService.createFromTemplateUid(templateUid, role)
    }

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    open suspend fun getAllRoles(
        pageable: Pageable,
        @QueryValue accountUid: UUID?,
        @QueryValue searchTerm: String?
    ): PaginatedResponse<RoleExtendedDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val result = roleService.getRoleListExtended(pageable, accountUid, searchTerm)
        log.info("Fetched roles list with page: ${sortedPageable.offset}, pageSize: ${sortedPageable.size}, accountUid: ${accountUid}, searchTerm: ${searchTerm ?: ""}, roles.size: ${result.items.size}")
        return result
    }
}
