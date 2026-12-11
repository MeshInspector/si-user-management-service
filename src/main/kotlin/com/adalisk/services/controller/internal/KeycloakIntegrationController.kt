package com.adalisk.services.controller.internal

import com.adalisk.services.dto.KeycloakUserLookupRequestDto
import com.adalisk.services.dto.KeycloakUserLookupResponseDto
import com.adalisk.services.dto.UserExistsRequestDto
import com.adalisk.services.dto.UserExistsResponseDto
import com.adalisk.services.service.UserService
import io.micronaut.context.annotation.Value
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_ANONYMOUS
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.slf4j.LoggerFactory

@Controller("/v1/keycloak")
@OpenAPIGroup("private")
@Tag(name = "Keycloak Integration")
@Secured(IS_ANONYMOUS)
@SecurityRequirement(name = "")
open class KeycloakIntegrationController(
    private val userService: UserService,
    @Value("\${user-management.api-token}") private val apiToken: String,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Post("/users/lookup-by-email")
    @Operation(
        summary = "Find a user by email for the Keycloak cognito federation provider",
        description = "Returns 404 when the address is unknown, which the provider reads as no such user and " +
            "turns into an ordinary failed login. uid is what Keycloak adopts as its own user id.",
    )
    open suspend fun lookupByEmail(
        @Header("Authorization") authHeader: String? = null,
        @Body @Valid request: KeycloakUserLookupRequestDto,
    ): HttpResponse<KeycloakUserLookupResponseDto> {
        if (!authorized(authHeader, request.email)) return HttpResponse.unauthorized()

        val user = userService.findUserByEmail(request.email)
        if (user == null) {
            log.info("Keycloak lookup found no user for email: ${request.email}")
            return HttpResponse.notFound()
        }

        return HttpResponse.ok(
            KeycloakUserLookupResponseDto(
                uid = user.uid,
                email = user.email,
                firstName = user.firstName,
                lastName = user.lastName,
                disabled = user.disabled,
            )
        )
    }

    @Produces(APPLICATION_JSON)
    @Post("/users/exists-by-email")
    @Operation(
        summary = "Whether UMS already knows this email",
        description = "Lets the Keycloak registration form reject a duplicate before Keycloak creates a user. " +
            "Catches the case Keycloak cannot see: a user imported from Cognito with no Keycloak account. " +
            "Same answer as /v1/users/exists-by-email, guarded by the api token instead of a permission.",
    )
    open suspend fun existsByEmail(
        @Header("Authorization") authHeader: String? = null,
        @Body @Valid request: UserExistsRequestDto,
    ): HttpResponse<UserExistsResponseDto> {
        if (!authorized(authHeader, request.email)) return HttpResponse.unauthorized()

        return HttpResponse.ok(
            UserExistsResponseDto(exists = userService.checkUserExistsByEmail(request.email))
        )
    }

    private fun authorized(authHeader: String?, email: String): Boolean {
        if (authHeader == "Bearer $apiToken") return true
        log.warn("Unauthorized keycloak integration call for email: $email")
        return false
    }
}
