package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.EntityPaginatedResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.dto.RoleTemplatePermissionsDto
import com.adalisk.services.service.RoleTemplateService
import io.micronaut.data.model.Pageable
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.annotation.Nullable
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/role-templates")
@PermissionsAllowed(ROOT_ADMIN)
@OpenAPIGroup("private")
@Tag(name = "Role Templates")
open class RoleTemplateController(private val roleTemplateService: RoleTemplateService) {
  private val log = LoggerFactory.getLogger(javaClass)

  @Produces(APPLICATION_JSON)
  @Status(HttpStatus.OK)
  @Get("/{roleTemplateUid}")
  open suspend fun getByUid(@PathVariable roleTemplateUid: UUID): RoleTemplateDto {
    return roleTemplateService.getByUid(roleTemplateUid)
  }

  @Produces(APPLICATION_JSON)
  @Status(HttpStatus.OK)
  @Post("/")
  open suspend fun create(@Body template: RoleTemplateDto): RoleTemplateDto {
    return roleTemplateService.create(template)
  }

  @Produces(APPLICATION_JSON)
  @Put("/{roleTemplateUid}")
  @Status(HttpStatus.OK)
  open suspend fun update(
      @PathVariable roleTemplateUid: UUID,
      @Body template: RoleTemplateDto,
  ): RoleTemplateDto {
    return roleTemplateService.update(roleTemplateUid, template)
  }

  @Delete("/{roleTemplateUid}")
  @Status(HttpStatus.NO_CONTENT)
  open suspend fun delete(@PathVariable roleTemplateUid: UUID) {
    roleTemplateService.deleteByUid(roleTemplateUid)
  }

  @Produces(APPLICATION_JSON)
  @Get("/{roleTemplateUid}/permissions")
  @Status(HttpStatus.OK)
  open suspend fun getRoleTemplatePermissions(
      @PathVariable roleTemplateUid: UUID
  ): RoleTemplatePermissionsDto {
    return roleTemplateService.getRoleTemplatePermissions(roleTemplateUid)
  }

  @Post("/{roleTemplateUid}/permissions/{permissionUid}")
  @Status(HttpStatus.NO_CONTENT)
  open suspend fun assignPermissionToRole(
      @PathVariable roleTemplateUid: UUID,
      @PathVariable permissionUid: UUID,
  ) {
    roleTemplateService.assignPermissionToRoleTemplate(roleTemplateUid, permissionUid)
  }

  @Delete("/{roleTemplateUid}/permissions/{permissionUid}")
  @Status(HttpStatus.NO_CONTENT)
  open suspend fun unassignPermissionFromRole(
      @PathVariable roleTemplateUid: UUID,
      @PathVariable permissionUid: UUID,
  ) {
    roleTemplateService.unassignPermissionFromRoleTemplate(roleTemplateUid, permissionUid)
  }

  @Produces(APPLICATION_JSON)
  @Get("/")
  @Status(HttpStatus.OK)
  open suspend fun list(
      pageable: Pageable,
      @Nullable @QueryValue("searchTerm") searchTerm: String?,
  ): PaginatedResponse<RoleTemplateDto> {
    val result = roleTemplateService.list(pageable, searchTerm)
    return EntityPaginatedResponse(
        items = result.content,
        totalCount = result.totalSize,
        page = pageable.number,
        pageSize = pageable.size,
    )
  }
}
