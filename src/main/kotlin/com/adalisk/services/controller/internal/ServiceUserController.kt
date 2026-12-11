package com.adalisk.services.controller.internal

import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.service.ApiIntegrationService
import io.micronaut.context.annotation.Value
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Produces
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_ANONYMOUS
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/service-users")
@OpenAPIGroup("private")
@Tag(name = "Service Users")
@Secured(IS_ANONYMOUS)
@SecurityRequirement(name = "")
open class ServiceUserController(
    private val apiIntegrationService: ApiIntegrationService,
    @Value("\${user-management.api-token}") private val apiToken: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Get("/by-account/{accountUid}")
    @Operation(
        summary = "Read the API integration service user of an account together with its effective permissions",
        description = "For the token service, which resolves an API key to an account and needs to know what " +
            "that account's service user may do. Guarded by the api token instead of a permission, because the " +
            "caller has no user token of that account. Returns 404 when the account has no integration.",
    )
    open suspend fun getServiceUserByAccountUid(
        @Header("Authorization") authHeader: String? = null,
        @PathVariable accountUid: UUID,
    ): HttpResponse<UserEffectivePermissionsDto> {
        if (authHeader != "Bearer $apiToken") {
            log.warn("Unauthorized service user lookup for account uid: $accountUid")
            return HttpResponse.unauthorized()
        }

        val serviceUser = apiIntegrationService.getServiceUserPermissions(accountUid)
            ?: return HttpResponse.notFound()

        return HttpResponse.ok(serviceUser)
    }
}
