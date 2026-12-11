package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.StatusPageOverrideDto
import com.adalisk.services.dto.StatusPageOverrideRequestDto
import com.adalisk.services.statuspage.StatusPageOverrideService
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag

@Controller("/v1/status-page/overrides")
@PermissionsAllowed(ROOT_ADMIN)
@OpenAPIGroup("private")
@Tag(name = "Status Page Overrides")
open class StatusPageOverrideController(private val statusPageOverrideService: StatusPageOverrideService) {

    @Produces(APPLICATION_JSON)
    @Get
    @Operation(summary = "List the manual status overrides of the public status page")
    open suspend fun findAll(): List<StatusPageOverrideDto> = statusPageOverrideService.findAll()

    @Produces(APPLICATION_JSON)
    @Put("/{checkId}")
    @Operation(summary = "Set the status and customer-facing message of a status page check, replacing its probe status")
    open suspend fun put(@PathVariable checkId: String, @Body request: StatusPageOverrideRequestDto): StatusPageOverrideDto =
        statusPageOverrideService.put(checkId, request)

    @Delete("/{checkId}")
    @Status(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove the override of a status page check")
    open suspend fun delete(@PathVariable checkId: String) = statusPageOverrideService.delete(checkId)

    @Delete
    @Status(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove every status override")
    open suspend fun deleteAll() = statusPageOverrideService.deleteAll()
}
