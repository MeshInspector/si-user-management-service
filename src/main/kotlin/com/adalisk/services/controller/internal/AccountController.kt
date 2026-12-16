package com.adalisk.services.controller.internal

import com.adalisk.services.auth.Permission
import com.adalisk.services.auth.PermissionsAllowed
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountLimitsDto
import com.adalisk.services.dto.AccountLimitsOverrideRequestDto
import com.adalisk.services.dto.AccountLimitsOverrideResponseDto
import com.adalisk.services.dto.AccountRelation
import com.adalisk.services.dto.AccountStatusUpdateDto
import com.adalisk.services.dto.AccountUidsRequestDto
import com.adalisk.services.dto.AccountUsersLimitDto
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.ApiIntegrationDto
import com.adalisk.services.dto.CreateApiIntegrationDto
import com.adalisk.services.dto.AccountsWithOwnerListResponse
import com.adalisk.services.dto.ListResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RegionRestrictedAccountsDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.limits.AccountLimitsService
import com.adalisk.services.service.AccessControlService
import com.adalisk.services.service.AccountService
import com.adalisk.services.service.ApiIntegrationService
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
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Put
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

@Controller("/v1/accounts")
@OpenAPIGroup("private")
@Tag(name = "Accounts")
open class AccountController(
    private val accountService: AccountService,
    private val userService: UserService,
    private val apiIntegrationService: ApiIntegrationService,
    private val accountLimitsService: AccountLimitsService,
    private val accessControlService: AccessControlService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.MANAGE_SUB_ACCOUNTS)
    @Produces(APPLICATION_JSON)
    @Post("/")
    @Status(HttpStatus.OK)
    @Operation(
        summary = "Create an account",
        description = "When ownerUid is omitted, the caller becomes the owner. A root admin creates a standalone account. " +
            "A caller with manage_sub_accounts creates a sub-account of its own account: the app name is inherited " +
            "from the parent and ownerUid may only point to the caller.",
    )
    open suspend fun createAccount(@Body accountDto: AccountDto): AccountDto {
        return accountService.createAccountForCurrentUser(accountDto)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Get("/")
    @Status(HttpStatus.OK)
    @Operation(
        summary = "Search accounts",
        description = "Root admin only: searches all accounts. relation=PARENT keeps accounts that have sub-accounts, " +
            "SUB keeps accounts that have a parent. Sub-account managers use GET /v1/accounts/current/sub-accounts.",
    )
    open suspend fun searchAccounts(
        pageable: Pageable,
        @QueryValue searchTerm: String?,
        @QueryValue appName: String?,
        @QueryValue relation: AccountRelation?,
    ): PaginatedResponse<AccountWithOwnerDto> {
        val result = accountService.getAccountsWithOwner(pageable, searchTerm, appName, relation)
        log.info("Fetched accounts list with page: ${pageable.offset}, pageSize: ${pageable.size}, searchTerm: ${searchTerm ?: ""}, accounts.size: ${result.items.size}")
        return result
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Get("/region-restricted")
    @Status(HttpStatus.OK)
    @Operation(
        summary = "List accounts in restricted regions",
        description = "Uids of all accounts whose region is restricted for region-restricted root admins (US by default). " +
            "Used by other services to filter cross-account lists.",
    )
    open suspend fun getRegionRestrictedAccounts(): RegionRestrictedAccountsDto =
        RegionRestrictedAccountsDto(accountService.getRegionRestrictedAccountUids())

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Post("/by-uids")
    @Status(HttpStatus.OK)
    open suspend fun getAccountsByUids(@Valid @Body requestDto: AccountUidsRequestDto): ListResponse<AccountWithOwnerDto> {
        log.info("Fetching accounts by UIDs, count: ${requestDto.uids.size}")
        val result = accountService.getAccountsByUids(requestDto.uids)
        return AccountsWithOwnerListResponse(result)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Put("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun updateAccount(@PathVariable uid: UUID, @Body account: AccountDto): AccountDto {
        return accountService.updateAccount(uid, account)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Delete("/{uid}")
    @Status(HttpStatus.NO_CONTENT)
    open suspend fun deleteAccount(@PathVariable uid: UUID) {
        accountService.safeDeleteAccount(uid)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Patch("/{uid}")
    @Produces(APPLICATION_JSON)
    @Status(HttpStatus.OK)
    open suspend fun updateAccountStatus(
        @PathVariable uid: UUID,
        @Body update: AccountStatusUpdateDto
    ): AccountDto {
        return accountService.updateStatus(uid, update.enabled)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Post("/{uid}/api-integrations")
    @Operation(
        summary = "Create the API integration service user of any account",
        description = "The cross-account counterpart of POST /v1/accounts/current/api-integrations. " +
            "An account has a single integration: repeated calls return the existing one with 200 instead of 201.",
    )
    open suspend fun createApiIntegration(
        @PathVariable uid: UUID,
        @Nullable @Valid @Body request: CreateApiIntegrationDto?,
    ): HttpResponse<ApiIntegrationDto> {
        val result = apiIntegrationService.createApiIntegration(request?.name, uid)
        log.info("API integration for account $uid: created=${result.created}")

        return if (result.created) {
            HttpResponse.created(result.integration)
        } else {
            HttpResponse.ok(result.integration)
        }
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Consumes(MediaType.ALL)
    @Delete("/{uid}/api-integrations")
    @Status(HttpStatus.NO_CONTENT)
    @Operation(
        summary = "Delete the API integration service user of any account",
        description = "Returns 404 when the account has no integration.",
    )
    open suspend fun deleteApiIntegration(@PathVariable uid: UUID) {
        apiIntegrationService.deleteApiIntegration(uid)
        log.info("Deleted the API integration of account $uid")
    }

    // TODO: ACCOUNT_ADMIN should not be here, only ROOT_ADMIN. Use CurrentAccountController instead.
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN, Permission.MANAGE_SUB_ACCOUNTS)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}")
    @Status(HttpStatus.OK)
    open suspend fun getAccountByUid(@PathVariable uid: UUID): AccountDto {
        return accountService.getAccountByUid(uid)
    }

    @Secured(IS_AUTHENTICATED)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/limits")
    @Operation(
        summary = "Read the effective limits of an account",
        description = "Accepts a user token of the account, of its parent with manage_sub_accounts, " +
            "or of a root admin. A null limit means unlimited.",
    )
    open suspend fun getAccountLimits(@PathVariable uid: UUID): AccountLimitsDto {
        if (!accessControlService.canViewAccount(uid) && !accessControlService.canViewSubAccount(uid)) {
            log.warn("User attempted to read limits of account uid: $uid")
            throw IllegalAccessException("Insufficient permissions to read limits of account uid: $uid")
        }
        return accountLimitsService.getEffectiveLimits(uid)
    }

    @Secured(IS_AUTHENTICATED)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/limits/users")
    @Operation(
        summary = "Read how many active users an account has and its maxUsersPerAccount limit",
        description = "Same access as the account limits. A null max means unlimited.",
    )
    open suspend fun getAccountUsersLimit(@PathVariable uid: UUID): AccountUsersLimitDto {
        if (!accessControlService.canViewAccount(uid) && !accessControlService.canViewSubAccount(uid)) {
            log.warn("User attempted to read users limit of account uid: $uid")
            throw IllegalAccessException("Insufficient permissions to read users limit of account uid: $uid")
        }
        return accountLimitsService.getUsersLimit(uid)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/limits/override")
    @Operation(summary = "Read the limits override of an account together with its effective limits")
    open suspend fun getAccountLimitsOverride(@PathVariable uid: UUID): AccountLimitsOverrideResponseDto {
        accessControlService.ensureAccountRegionAccessible(uid)
        return accountLimitsService.getOverride(uid)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Consumes(APPLICATION_JSON)
    @Put("/{uid}/limits/override")
    @Operation(
        summary = "Replace the limits override of an account",
        description = "Limits not listed are inherited from the plan or the default; -1 means unlimited.",
    )
    open suspend fun putAccountLimitsOverride(
        @PathVariable uid: UUID,
        @Body request: AccountLimitsOverrideRequestDto,
    ): AccountLimitsOverrideResponseDto {
        accessControlService.ensureAccountRegionAccessible(uid)
        log.info("Setting limits override for account uid: $uid, limits: ${request.limits}, reason: ${request.reason}")
        return accountLimitsService.putOverride(uid, request)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Delete("/{uid}/limits/override")
    @Status(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove the limits override of an account")
    open suspend fun deleteAccountLimitsOverride(@PathVariable uid: UUID) {
        accessControlService.ensureAccountRegionAccessible(uid)
        log.info("Removing limits override for account uid: $uid")
        accountLimitsService.deleteOverride(uid)
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/sub-accounts")
    @Status(HttpStatus.OK)
    @Operation(
        summary = "List sub-accounts of an account",
        description = "Root admin only. Without page/size returns the first 100 sub-accounts. " +
            "Sub-account managers use GET /v1/accounts/current/sub-accounts.",
    )
    open suspend fun getSubAccounts(
        pageable: Pageable,
        @PathVariable uid: UUID,
        @QueryValue searchTerm: String?,
    ): PaginatedResponse<AccountWithOwnerDto> {
        accessControlService.ensureAccountRegionAccessible(uid)
        val result = accountService.getSubAccounts(uid, pageable, searchTerm)
        log.info("Fetched sub-accounts of account $uid, searchTerm: ${searchTerm ?: ""}, accounts.size: ${result.items.size}")
        return result
    }

    // TODO: ACCOUNT_ADMIN should not be here, only ROOT_ADMIN. Use CurrentAccountController instead.
    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.ACCOUNT_ADMIN, Permission.MANAGE_SUB_ACCOUNTS)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/roles")
    @Status(HttpStatus.OK)
    open suspend fun getAccountRolesByUid(
        pageable: Pageable,
        @PathVariable uid: UUID,
        @QueryValue searchTerm: String?
    ): PaginatedResponse<RoleExtendedDto> {
        val result = accountService.getAccountRoles(uid, pageable, searchTerm)
        log.info("Fetched account ($uid) roles with page: ${pageable.offset}, pageSize: ${pageable.size}, searchTerm: ${searchTerm ?: ""}, roles.size: ${result.items.size}")
        return result
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN, Permission.MANAGE_SUB_ACCOUNTS)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/users")
    @Status(HttpStatus.OK)
    open suspend fun getAccountUsers(
        pageable: Pageable,
        @PathVariable uid: UUID,
        @QueryValue searchTerm: String?
    ): PaginatedResponse<UsersListItemDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val result = userService.getUsersListForAccount(uid, sortedPageable, searchTerm)
        log.info("Fetched account ($uid) users with page: ${sortedPageable.number}, pageSize: ${sortedPageable.size}, searchTerm: ${searchTerm ?: ""}, users.size: ${result.items.size}")
        return result
    }

    @PermissionsAllowed(Permission.ROOT_ADMIN)
    @Produces(APPLICATION_JSON)
    @Get("/{uid}/users/by-permission")
    @Status(HttpStatus.OK)
    open suspend fun getAccountUsersByPermission(
        pageable: Pageable,
        @PathVariable uid: UUID,
        @QueryValue searchTerm: String?,
        @QueryValue includePermission: String?,
        @QueryValue excludePermission: String?,
    ): PaginatedResponse<UserDto> {
        val sortedPageable = if (pageable.sort == Sort.UNSORTED) {
            pageable.order("id", Sort.Order.Direction.DESC)
        } else {
            pageable
        }
        val result = userService.getAccountUsersFilteredByPermission(
            uid,
            sortedPageable,
            searchTerm,
            includePermission,
            excludePermission,
        )
        log.info(
            "Fetched account ($uid) users by permission with page: ${sortedPageable.number}, " +
                "pageSize: ${sortedPageable.size}, searchTerm: ${searchTerm ?: ""}, " +
                "includePermission: ${includePermission ?: ""}, excludePermission: ${excludePermission ?: ""}, " +
                "users.size: ${result.items.size}"
        )
        return result
    }
}
