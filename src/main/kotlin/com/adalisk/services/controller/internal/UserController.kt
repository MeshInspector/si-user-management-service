package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission.ACCOUNT_ADMIN
import com.adalisk.services.auth.Permission.MANAGE_SUB_ACCOUNTS
import com.adalisk.services.auth.Permission.ROOT_ADMIN
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.MoveUserToAccountDto
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RegionRestrictedAccessUpdateDto
import com.adalisk.services.dto.RegisterUserDto
import com.adalisk.services.dto.UpdateAppNameDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserExistsRequestDto
import com.adalisk.services.dto.UserExistsResponseDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.dto.toUserDto
import com.adalisk.services.service.AccessControlService
import com.adalisk.services.service.UserImportService
import com.adalisk.services.service.UserService
import io.micronaut.context.annotation.Value
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.Sort
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_ANONYMOUS
import io.micronaut.security.rules.SecurityRule.IS_AUTHENTICATED
import io.swagger.v3.oas.annotations.tags.Tag
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import java.util.UUID

private const val X_AUTHORIZATION_HEADER = "X-Authorization"

@Controller("/v1/users")
@OpenAPIGroup("private")
@Tag(name = "Users (Private)")
open class UserController(
    val userService: UserService,
    @Value("\${user-management.api-token}") private val apiToken: String,
    private val userImportService: UserImportService,
    private val userSecurityContext: UserSecurityContext,
    private val accessControlService: AccessControlService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN)
    open suspend fun searchUsers(
        pageable: Pageable,
        @QueryValue searchTerm: String?,
    ): PaginatedResponse<UsersListItemDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val usersPageResponse = userService.getUsersList(sortedPageable, searchTerm)
        log.info("Fetched users list with page: ${sortedPageable.number}, pageSize: ${sortedPageable.size}, totalCount: ${usersPageResponse.totalCount}, users.size: ${usersPageResponse.items.size}")
        return usersPageResponse
    }

    /**
     * Important: This API is only for tests and not intended to be used in production.
     * Users should be created via registerUser endpoint.
     */
    @Produces(APPLICATION_JSON)
    @Post("/")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN)
    open suspend fun createUser(
        @Body user: UserDto,
        @QueryValue(defaultValue = "MESHINSPECTOR") appName: AppName,
    ): UserDto {
        user.accountUid?.let { accessControlService.ensureAccountRegionAccessible(it) }
        return userService.registerUser(user, appName)
    }

    @Produces(APPLICATION_JSON)
    @Post("/actions/import")
    @Secured(IS_AUTHENTICATED)
    open suspend fun importFromIdentityProvider(
        @Header(X_AUTHORIZATION_HEADER) xAuthHeader: String?,
        @QueryValue email: String? = null
    ): HttpResponse<Unit> {
        log.warn("Starting user import from identity provider")
        // We need to be able to import users even if there are no registered users in the system
        if (!userSecurityContext.hasPermission(ROOT_ADMIN) && xAuthHeader != apiToken) {
            log.warn("Unauthorized import attempt by user")
            return HttpResponse.unauthorized()
        }

        if (email.isNullOrBlank()) {
            if (userSecurityContext.isRegionRestricted()) {
                throw IllegalAccessException("Region-restricted users cannot import all users")
            }
            log.info("Importing all the users")
            userImportService.reImportUsersAsync()
        } else {
            log.info("Importing single user by email: $email")
            userImportService.importUserByEmail(email)
        }

        return HttpResponse.noContent()
    }

    @Produces(APPLICATION_JSON)
    @Secured(IS_ANONYMOUS)
    @SecurityRequirement(name = "")
    @Post("/actions/register")
    open suspend fun registerUser(@Header("Authorization") authHeader: String, @Body user: RegisterUserDto): HttpResponse<UserDto> {
        if (authHeader != "Bearer $apiToken") { // API Token checks whether the request is called from sign in lambda
            log.warn("Unauthorized registration attempt with email: ${user.email}")
            return HttpResponse.unauthorized()
        }
        log.info("Registering user with email: ${user.email} and app name: ${user.appName}")
        return HttpResponse.ok(userService.registerUser(user.toUserDto(), user.appName)) // Important: uid is taken from the request body and corresponds to the user's "sub" field in the cognito
    }

    @Produces(APPLICATION_JSON)
    @Secured(IS_ANONYMOUS)
    @SecurityRequirement(name = "")
    @Post("/{uid}/appname")
    open suspend fun updateUserAppName(@Header("Authorization") authHeader: String, @PathVariable uid: UUID, @Body appNameDto: UpdateAppNameDto): HttpResponse<UserDto> {
        if (authHeader != "Bearer $apiToken") { // API Token checks whether the request is called from sign in lambda
            log.warn("Unauthorized app name change attempt with uid: $uid")
            return HttpResponse.unauthorized()
        }
        userService.updateAppName(uid, appNameDto.appName)
        return HttpResponse.noContent()
    }

    @Produces(APPLICATION_JSON)
    @Secured(IS_ANONYMOUS)
    @SecurityRequirement(name = "")
    @Put("/{uid}/account")
    @Operation(
        summary = "Move a user to another account",
        description = "Called by AMS when a registered user accepts an invitation. The user loses all roles and groups " +
            "of the old account and gets the default roles of the new one plus roleUids. Guarded by the api token.",
    )
    open suspend fun moveUserToAccount(
        @Header("Authorization") authHeader: String?,
        @PathVariable uid: UUID,
        @Body request: MoveUserToAccountDto,
    ): HttpResponse<UserDto> {
        if (authHeader != "Bearer $apiToken") {
            log.error("Unauthorized attempt to move user $uid to account ${request.accountUid}")
            return HttpResponse.unauthorized()
        }
        return HttpResponse.ok(userService.moveUserToAccount(uid, request.accountUid, request.roleUids))
    }

    @Produces(APPLICATION_JSON)
    @Put("/{uid}/region-restricted-access")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN)
    @Operation(
        summary = "Set or clear the region restriction of a user",
        description = "A region-restricted root admin has no access to accounts in restricted regions (US by default). " +
            "Only a root admin without the restriction can change it, for any user including themselves.",
    )
    open suspend fun updateRegionRestrictedAccess(
        @PathVariable uid: UUID,
        @Body request: RegionRestrictedAccessUpdateDto,
    ): UserDto = userService.updateRegionRestrictedAccess(uid, request.regionRestrictedAccess)

    @Produces(APPLICATION_JSON)
    @Post("/exists-by-email")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN, ACCOUNT_ADMIN, MANAGE_SUB_ACCOUNTS)
    open suspend fun getExistsByEmail(@Body @Valid request: UserExistsRequestDto): UserExistsResponseDto {
        log.info("Fetching user existence by email: ${request.email}")
        return UserExistsResponseDto(exists = userService.checkUserExistsByEmail(request.email))
    }

    /**
     * Temporary API to test error logging in production. Not intended to be used in production or called by any client.
     */
    @Produces(APPLICATION_JSON)
    @Get("/exception")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(ROOT_ADMIN)
    open suspend fun logError() {
        log.error("This is a test error log", RuntimeException("Test exception for logging"))
    }
}
