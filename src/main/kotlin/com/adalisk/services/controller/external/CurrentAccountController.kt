package com.adalisk.services.controller.external

import com.adalisk.services.auth.Permission
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountLimitsDto
import com.adalisk.services.limits.AccountLimitsService
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.ApiIntegrationDto
import com.adalisk.services.dto.CreateApiIntegrationDto
import com.adalisk.services.dto.CurrentAccountUpdateDto
import com.adalisk.services.dto.GroupsWithRolesListDto
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.PermissionsListDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.service.AccountService
import com.adalisk.services.service.ApiIntegrationService
import com.adalisk.services.service.GroupService
import com.adalisk.services.service.PermissionService
import com.adalisk.services.service.UserService
import io.micronaut.core.annotation.Nullable
import io.micronaut.data.model.Pageable
import io.micronaut.data.model.Sort
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Consumes
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Patch
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.annotation.Status
import io.micronaut.openapi.annotation.OpenAPIGroup
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_AUTHENTICATED
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import java.util.UUID

@Controller("/v1/accounts/current")
@OpenAPIGroup("public", "private")
@Tag(name = "Current Account")
open class CurrentAccountController(
    private val accountService: AccountService,
    private val groupService: GroupService,
    private val userService: UserService,
    private val permissionService: PermissionService,
    private val apiIntegrationService: ApiIntegrationService,
    private val userSecurityContext: UserSecurityContext,
    private val accountLimitsService: AccountLimitsService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun getCurrentAccount(): AccountDto {
        val accountUid = userSecurityContext.getAccountUid()
        val result = accountService.getAccountByUid(accountUid)
        log.info("Fetched current account with uid: $accountUid")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/limits")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    @Operation(
        summary = "Read the effective limits of the current account",
        description = "Account override, then the plan's limits, then the default. A null limit means unlimited.",
    )
    open suspend fun getCurrentAccountLimits(): AccountLimitsDto =
        accountLimitsService.getEffectiveLimits(userSecurityContext.getAccountUid())

    @Produces(APPLICATION_JSON)
    @Patch("/")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun updateCurrentAccount(@Valid @Body updateDto: CurrentAccountUpdateDto): AccountDto {
        val accountUid = userSecurityContext.getAccountUid()
        val result = accountService.updateCurrentAccount(accountUid, updateDto.accountName)
        log.info("Updated current account name with uid: $accountUid")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/sub-accounts")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.MANAGE_SUB_ACCOUNTS)
    @Operation(
        summary = "List sub-accounts of the current account",
        description = "Without page/size returns the first 100 sub-accounts. Always scoped to the caller's own account, including for a root admin.",
    )
    open suspend fun getCurrentAccountSubAccounts(
        pageable: Pageable,
        @QueryValue searchTerm: String?,
    ): PaginatedResponse<AccountWithOwnerDto> {
        val result = accountService.getCurrentAccountSubAccounts(pageable, searchTerm)
        log.info("Fetched current account sub-accounts, searchTerm: ${searchTerm ?: ""}, accounts.size: ${result.items.size}")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/roles")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun getCurrentAccountRoles(
        pageable: Pageable,
        @QueryValue searchTerm: String?
    ): PaginatedResponse<RoleExtendedDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val accountUid = userSecurityContext.getAccountUid()
        val result = accountService.getAccountRoles(accountUid, pageable, searchTerm)
        log.info("Fetched current account roles with page: ${sortedPageable.number}, pageSize: ${sortedPageable.size}, searchTerm: ${searchTerm ?: ""}, roles.size: ${result.items.size}")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/users")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun getCurrentAccountUsers(
        pageable: Pageable,
        @QueryValue searchTerm: String?
    ): PaginatedResponse<UsersListItemDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val accountUid = userSecurityContext.getAccountUid()
        val result = userService.getUsersListForAccount(accountUid, sortedPageable, searchTerm)
        log.info("Fetched current account users with page: ${sortedPageable.number}, pageSize: ${sortedPageable.size}, searchTerm: ${searchTerm ?: ""}, users.size: ${result.items.size}")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/users/by-permission")
    @Status(HttpStatus.OK)
    @Secured(IS_AUTHENTICATED)
    open suspend fun getCurrentAccountUsersByPermission(
        pageable: Pageable,
        @QueryValue searchTerm: String?,
        @QueryValue includePermission: String?,
        @QueryValue excludePermission: String?,
    ): PaginatedResponse<UserDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val accountUid = userSecurityContext.getAccountUid()
        val result = userService.getAccountUsersFilteredByPermission(
            accountUid,
            sortedPageable,
            searchTerm,
            includePermission,
            excludePermission,
        )
        log.info(
            "Fetched current account users by permission with page: ${sortedPageable.number}, " +
                "pageSize: ${sortedPageable.size}, searchTerm: ${searchTerm ?: ""}, " +
                "includePermission: ${includePermission ?: ""}, excludePermission: ${excludePermission ?: ""}, " +
                "users.size: ${result.items.size}"
        )
        return result
    }

    @Produces(APPLICATION_JSON)
    @Get("/permissions")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun getCurrentAccountPermissions(): PermissionsListDto {
        val accountUid = userSecurityContext.getAccountUid()
        val result = permissionService.getPermissionsByAccountUid(accountUid)
        log.info("Fetched current account permissions for account: $accountUid, count: ${result.size}")
        return PermissionsListDto(result)
    }

    @Produces(APPLICATION_JSON)
    @Get("/groups")
    @Status(HttpStatus.OK)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    open suspend fun getCurrentAccountGroups(): GroupsWithRolesListDto {
        val accountUid = userSecurityContext.getAccountUid()
        val result = groupService.getGroupListWithRolesAndAccount(accountUid)
        log.info("Fetched current account groups for account: $accountUid, groups.size: ${result.groups.size}")
        return result
    }

    @Produces(APPLICATION_JSON)
    @Post("/api-integrations")
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    @Operation(
        summary = "Create the API integration for the current account",
        description = "Sets up the identity an external system acts as when it calls the API with an issued " +
            "API key. It cannot sign in and has no password. An account has a single integration: repeated " +
            "calls return the existing one with 200 instead of 201.",
    )
    open suspend fun createApiIntegration(
        @Nullable @Valid @Body request: CreateApiIntegrationDto?,
    ): HttpResponse<ApiIntegrationDto> {
        val result = apiIntegrationService.createApiIntegration(request?.name, userSecurityContext.getAccountUid())
        log.info("API integration for account ${result.integration.accountUid}: created=${result.created}")

        return if (result.created) {
            HttpResponse.created(result.integration)
        } else {
            HttpResponse.ok(result.integration)
        }
    }

    @Produces(APPLICATION_JSON)
    @Consumes(MediaType.ALL)
    @Delete("/api-integrations")
    @Status(HttpStatus.NO_CONTENT)
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN)
    @Operation(
        summary = "Delete the API integration of the current account",
        description = "Any API key issued for the integration stops working. Returns 404 when the account has " +
            "no integration.",
    )
    open suspend fun deleteApiIntegration() {
        val accountUid = userSecurityContext.getAccountUid()
        apiIntegrationService.deleteApiIntegration(accountUid)
        log.info("Deleted the API integration of account $accountUid")
    }
}
