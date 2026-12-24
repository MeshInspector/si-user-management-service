package com.adalisk.services.service

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.cache.CacheClient
import com.adalisk.services.client.CloudApiClient
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.EntityPaginatedResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RESTRICTION_CASE_CODE
import com.adalisk.services.dto.RESTRICTION_FILE_PATHS
import com.adalisk.services.dto.RoleSummaryDto
import com.adalisk.services.dto.UpdateCurrentUserDto
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.dto.UserGroupsDto
import com.adalisk.services.dto.UserPermissionsDto
import com.adalisk.services.dto.UserRolesDto
import com.adalisk.services.dto.UserSummaryDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.User
import com.adalisk.services.entity.Group
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.UserGroup
import com.adalisk.services.entity.UserRole
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.dto.toBillingStateDto
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.projection.toPaginatedResponse
import com.adalisk.services.projection.toSummaryDtoList
import com.adalisk.services.region.RegionAccessPolicy
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.storage.PublicTokenRecord
import com.adalisk.services.storage.PublicTokenStorage
import com.adalisk.services.limits.AccountLimit
import com.adalisk.services.limits.AccountLimitsEnforcer
import io.micrometer.core.instrument.MeterRegistry
import io.micronaut.context.annotation.Value
import io.micronaut.data.model.Pageable
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import kotlinx.coroutines.flow.toList
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.IllegalArgumentException

fun cacheKeyForUserPermissions(uniqueKey: String): String {
    return "user_permissions_$uniqueKey"
}

fun cacheKeyForUserPermissions(userUid: UUID) = cacheKeyForUserPermissions(userUid.toString())

@Singleton
open class UserService(
    private val userRepository: UserRepository,
    private val userRoleRepository: UserRoleRepository,
    private val userGroupRepository: UserGroupRepository,
    private val roleRepository: RoleRepository,
    private val groupRepository: GroupRepository,
    private val accountRepository: AccountRepository,
    private val accountBillingStateRepository: AccountBillingStateRepository,
    private val cognitoService: CognitoIdentityProviderWrapper,
    private val keycloakService: KeycloakAdminWrapper,
    private val accountService: AccountService,
    private val cacheClient: CacheClient,
    private val accessControlService: AccessControlService,
    private val regionAccessPolicy: RegionAccessPolicy,
    private val userSecurityContext: UserSecurityContext,
    private val publicTokenStorage: PublicTokenStorage,
    private val cloudApiClient: CloudApiClient,
    private val mailingListService: MailingListService,
    private val accountLimitsEnforcer: AccountLimitsEnforcer,
    @Value("\${user-management.api-token}") private val apiToken: String,
    meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val cacheHitCounter = meterRegistry.counter("user.permissions.cache.hits", "cache", "permissions")
    private val cacheMissCounter = meterRegistry.counter("user.permissions.cache.miss", "cache", "permissions")

    suspend fun getUsersList(pageable: Pageable, searchTerm: String?) = userRepository
        .searchUsersByKeyword(searchTerm, regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery(), pageable).toPaginatedResponse()

    @Transactional
    open suspend fun getUsersListForAccount(
        accountUid: UUID,
        pageable: Pageable,
        searchTerm: String?
    ): PaginatedResponse<UsersListItemDto> {
        if (!accountRepository.existsByUid(accountUid)) {
            throw ObjectNotFoundException("Account with uid $accountUid not found")
        }

        if (!accessControlService.canManageAccount(accountUid) && !accessControlService.canViewSubAccount(accountUid)) {
            log.warn("User attempted to read users from account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to read users from account uid: $accountUid")
        }

        val page = userRepository.searchUsersByKeywordInAccount(accountUid, searchTerm, pageable)
        return page.toPaginatedResponse()
    }

    @Transactional
    open suspend fun getAccountUsersFilteredByPermission(
        accountUid: UUID,
        pageable: Pageable,
        searchTerm: String?,
        includePermission: String?,
        excludePermission: String?,
    ): PaginatedResponse<UserDto> {
        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        accessControlService.ensureAccountRegionAccessible(accountUid)

        val page = userRepository.findUsersByAccountIdFilteredByPermission(
            accountId = account.id,
            searchTerm = searchTerm,
            excludePermission = excludePermission,
            includePermission = includePermission,
            pageable = pageable,
        )

        return EntityPaginatedResponse(
            items = page.content.map { it.toDto(account.uid, account.accountName) },
            totalCount = page.totalSize,
            page = page.pageNumber,
            pageSize = page.size,
        )
    }

    @Transactional
    open suspend fun checkUserExistsByEmail(email: String): Boolean {
        // do not need any user access verification
        // because user should be searched across all accounts
        return userRepository.existsByEmail(email)
    }

    open suspend fun findUserByEmail(email: String): User? =
        userRepository.findOneByEmailIgnoreCase(email)

    @Transactional
    open suspend fun updateStatus(uid: UUID, enabled: Boolean): UserDto {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")

        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")

        if (!accessControlService.canManageUsersInAccount(account.uid)) {
            log.warn("User attempted to update status for user uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to update user status for uid: $uid")
        }

        if (user.systemUser) {
            throw IllegalArgumentException("Cannot change status of system user with uid $uid")
        }

        if (user.disabled && enabled && !user.serviceUser) {
            ensureCanAddActiveUser(account)
        }

        user.disabled = !enabled
        user.updatedWhen = OffsetDateTime.now()
        val savedUser = userRepository.update(user)

        runCatching {
            if (user.disabled) {
                cognitoService.disableUser(savedUser.username)
            } else {
                cognitoService.enableUser(savedUser.username)
            }
        }.onFailure { log.error("Failed to change status of the user with username ${user.username} in Cognito", it) }

        runCatching { keycloakService.setUserEnabled(savedUser.uid, enabled) }
            .onFailure { log.error("Failed to change status of the user with uid ${savedUser.uid} in Keycloak", it) }

        cacheClient.evictItem(cacheKeyForUserPermissions(user.uid.toString()))

        return savedUser.toDto(account.uid, account.accountName)
    }

    @Transactional
    open suspend fun getUserByUid(uid: UUID): UserDto {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")
        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")
        if (!accessControlService.canViewAccount(account.uid) && !isOwnerOfCurrentAccount(user)) {
            log.warn("User attempted to read user information with uid: $uid from account: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read user with uid: $uid")
        }
        return user.toDto(account.uid, account.accountName)
    }

    @Transactional
    open suspend fun updateRegionRestrictedAccess(uid: UUID, regionRestrictedAccess: Boolean): UserDto {
        if (!userSecurityContext.hasRootPermission() || userSecurityContext.isRegionRestricted()) {
            log.warn("Region-restricted or non-root caller attempted to change region restriction of user $uid")
            throw IllegalAccessException("Only an unrestricted root admin can change region restriction of users")
        }
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")
        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with id ${user.accountId} not found")
        user.regionRestrictedAccess = regionRestrictedAccess
        val savedUser = userRepository.update(user)
        cacheClient.evictItem(cacheKeyForUserPermissions(uid))
        log.info("Region restriction of user $uid set to $regionRestrictedAccess")
        return savedUser.toDto(account.uid, account.accountName)
    }

    private suspend fun isOwnerOfCurrentAccount(user: User): Boolean =
        accountRepository.findByUid(userSecurityContext.getAccountUid())?.accountOwnerId == user.id

    @Transactional
    open suspend fun getUsersByUids(uids: List<UUID>): List<UserSummaryDto> {
        return userRepository.findUsersByUids(uids, regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery()).toSummaryDtoList()
    }

    open suspend fun userExists(uid: UUID): Boolean {
        val user = userRepository.findByUid(uid)
        return user != null
    }

    fun isMeshInspectorUser(userEmail: String): Boolean {
        return userEmail.endsWith("@meshinspector.com")
    }

    open suspend fun assignDefaultRolesOnUser(user: User, account: Account): List<UserRole> {
        if (account.accountOwnerId == user.id) {
            val defaultRoles = roleRepository.findDefaultRolesForAccount(
                account.id, user.id
            )
            return userRoleRepository.saveAll(defaultRoles.map { role ->
                UserRole(
                    userId = user.id,
                    roleId = role.id
                )
            }).toList()
        }
        return emptyList()
    }

    open suspend fun assignAutoAssignableRolesOnUser(user: User, account: Account): List<UserRole> {
        val autoAssignableRoles = roleRepository.findAutoAssignableRolesInAccount(
            account.id, user.id
        )
        return userRoleRepository.saveAll(autoAssignableRoles.map { role ->
            UserRole(
                userId = user.id,
                roleId = role.id
            )
        }).toList()
    }

    /**
     * TODO: This is temporary solution with assigning admin role to all users with @meshinspector.com email.
     * In the future, users will get admin role only if it is assigned by the admin user.
     */
    open suspend fun registerUser(
        userDto: UserDto,
        appName: AppName = AppName.MESHINSPECTOR,
        addToMailingList: Boolean = false,
    ): UserDto {
        val isNewAccount = userDto.accountUid == null
        val createdUser = createAccountWithUser(userDto, appName)

        if (isNewAccount && appName == AppName.SMILEINSPECTOR) {
            createBillingProfile(createdUser.accountUid!!)
        }

        if (addToMailingList) {
            mailingListService.subscribeInBackground(createdUser, appName)
        }

        return createdUser
    }

    @Transactional
    open suspend fun createAccountWithUser(userDto: UserDto, appName: AppName): UserDto {
        val account = if (userDto.accountUid != null) {
            accountRepository.findByUid(userDto.accountUid!!)
        } else {
            val accountDto = AccountDto(accountName = formAccountName(userDto), appName = appName)
            accountService.createAccount(accountDto)
        }

        if (account == null) {
            throw ObjectNotFoundException("Account (${userDto.accountUid}) not found")
        }

        if (userDto.accountUid != null) {
            ensureCanAddActiveUser(account)
        }

        val createdUser = createUserInAccount(userDto, account)

        return createdUser.toDto(account.uid, account.accountName)
    }

    private suspend fun ensureCanAddActiveUser(account: Account) {
        accountLimitsEnforcer.ensureCanCreate(account, AccountLimit.MAX_USERS_PER_ACCOUNT) {
            userRepository.countActiveRegularUsersByAccountId(account.id)
        }
    }

    private suspend fun createBillingProfile(accountUid: UUID) {
        try {
            cloudApiClient.createProfile(accountUid, "Bearer $apiToken")
            log.info("Created billing profile for account $accountUid")
        } catch (e: Exception) {
            log.error("Failed to create billing profile for account $accountUid", e)
        }
    }

    @Transactional
    open suspend fun updateAppName(userUid: UUID, appName: AppName) {
        val user = userRepository.findByUid(userUid) ?: throw ObjectNotFoundException("User with uid $userUid not found")
        val accounts = accountRepository.findByAccountOwnerId(user.id)
        accounts.forEach {
            it.appName = appName
            accountRepository.update(it)
        }
    }

    fun formAccountName(user: UserDto): String {
        if (user.firstName.isBlank() || user.lastName.isBlank()) {
            return "${user.email} Account"
        }
        return "${user.firstName} ${user.lastName} Account"
    }

    open suspend fun assignRootAdminRoleIfNeeded(user: User, account: Account) {
        if (account.id == AccountService.DEFAULT_ACCOUNT_ID && isMeshInspectorUser(user.email)) {
            log.info("Assigning admin role on $user")
            val adminRole = roleRepository.findRoleByName(account.id, RoleName.ROOT_ADMIN)
            if (adminRole == null) {
                log.error("Admin role not found in account ${account.uid}, cannot assign admin role to user ${user.uid} (${user.email})")
                return
            }
            assignRoleToUserIgnorePermissions(user.uid, adminRole.uid)
        }
    }

    @Transactional
    open suspend fun createUserInAccount(user: UserDto, account: Account): User {
        val userEntity = user.toEntity(account.id)
        val savedUser = userRepository.save(userEntity)
        if (account.accountOwnerId == null) { // the first user in the account becomes the owner
            account.accountOwnerId = savedUser.id
            accountRepository.update(account)
        }
        assignDefaultRolesOnUser(savedUser, account)
        assignAutoAssignableRolesOnUser(savedUser, account)
        assignRootAdminRoleIfNeeded(savedUser, account)

        assignRolesByUids(savedUser.uid, user.roleUids)

        return savedUser
    }

    @Transactional
    open suspend fun deleteUser(uid: UUID) {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")

        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")

        val canManageUsers = accessControlService.canManageUsersInAccount(account.uid)
        if (!canManageUsers && !accessControlService.canViewSubAccount(account.uid)) {
            log.warn("User attempted to delete user uid: $uid from account uid: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to delete user with uid: $uid")
        }

        if (user.systemUser)
            throw IllegalArgumentException("Cannot delete system user with uid $uid")

        if (user.serviceUser && !canManageUsers)
            throw IllegalArgumentException("Cannot delete service user with uid $uid")

        val isLastUserInAccount = userRepository.findByAccountId(account.id).all { it.id == user.id }
        if (account.accountOwnerId == user.id && !isLastUserInAccount) {
            throw IllegalArgumentException("Cannot delete user because this account has other users")
        }
        val deleteAccount = canManageUsers && isLastUserInAccount && accountService.isDeletable(account)

        accountRepository.findByAccountOwnerId(user.id)
            .filter { !deleteAccount || it.id != account.id }
            .forEach { ownedAccount ->
                accountRepository.update(ownedAccount.copy(accountOwnerId = null))
                log.info("Cleared owner of account ${ownedAccount.uid} because its owner ${user.uid} is being deleted")
            }

        if (user.serviceUser) {
            log.info("User ${user.uid} is a service user, it exists only in UMS and is deleted locally")
        } else {
            // User can be in one or both IDPs
            runCatching { cognitoService.deleteUser(user.username) }
                .onFailure { log.error("Failed to delete user with username ${user.username} from Cognito", it) }

            runCatching { keycloakService.deleteUser(user.uid) }
                .onFailure { log.error("Failed to delete user with uid ${user.uid} from Keycloak", it) }
        }

        cacheClient.evictItem(cacheKeyForUserPermissions(user.uid))

        userGroupRepository.deleteByUserId(user.id)
        userRoleRepository.deleteByUserId(user.id)
        userRepository.deleteById(user.id)

        if (deleteAccount) {
            accountService.deleteAccount(account.uid)
        }
    }

    @Transactional
    open suspend fun moveUserToAccount(uid: UUID, accountUid: UUID, roleUids: List<UUID>): UserDto {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")
        if (user.systemUser || user.serviceUser)
            throw IllegalArgumentException("Cannot move system or service user with uid $uid")

        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        if (user.accountId == account.id) {
            log.info("User $uid is already in account $accountUid, nothing to move")
            return user.toDto(account.uid, account.accountName)
        }
        if (!user.disabled) {
            ensureCanAddActiveUser(account)
        }

        val oldAccount = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with id ${user.accountId} not found")
        if (oldAccount.accountOwnerId == user.id) {
            if (userRepository.findByAccountId(oldAccount.id).any { it.id != user.id }) {
                throw IllegalArgumentException("Cannot move user $uid because they own account ${oldAccount.uid} that has other users")
            }
            accountRepository.update(oldAccount.copy(accountOwnerId = null))
        }

        switchAccount(user, account)
        assignRolesByUids(uid, roleUids)
        log.info("Moved user $uid from account ${oldAccount.uid} to account $accountUid")

        return user.toDto(account.uid, account.accountName)
    }

    private suspend fun switchAccount(user: User, account: Account) {
        if (user.regionRestrictedAccess && regionAccessPolicy.isRestrictedRegion(account.region)) {
            log.warn("Attempt to move region-restricted user ${user.uid} into account ${account.uid} of region ${account.region}")
            throw IllegalAccessException("Region-restricted user ${user.uid} cannot be moved into account ${account.uid}")
        }
        user.accountId = account.id
        userRepository.update(user)
        log.info("Account has changed for user ${user.uid}, reassigning default roles")
        // account has changed, we need to unassign all roles and groups from the user
        userGroupRepository.deleteByUserId(user.id)
        userRoleRepository.deleteByUserId(user.id)

        if (account.accountOwnerId == null) { // if no owner, make this user the owner
            account.accountOwnerId = user.id
            accountRepository.update(account)
        }

        assignDefaultRolesOnUser(user, account)
        assignAutoAssignableRolesOnUser(user, account)
        assignRootAdminRoleIfNeeded(user, account)

        cacheClient.evictItem(cacheKeyForUserPermissions(user.uid))
    }

    @Transactional
    open suspend fun updateUser(uid: UUID, userDto: UpdateUserDto, failOnSystemUser: Boolean = true): UserDto {
        val userToUpdate = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")

        if (failOnSystemUser && userToUpdate.systemUser)
            throw IllegalArgumentException("Cannot update system user with uid $uid")

        val userAccount = accountRepository.findById(userToUpdate.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${userToUpdate.accountId} not found")
        val account = userDto.accountUid?.let { accountRepository.findByUid(it) } ?: userAccount

        if (!accessControlService.canManageUsersInAccount(userAccount.uid)) {
            log.warn("User attempted to update user uid: $uid from account uid: ${userAccount.uid}")
            throw IllegalAccessException("Insufficient permissions to update user with uid: $uid")
        }

        if (userToUpdate.accountId != account.id) {
            if (!accessControlService.canSwitchUserBetweenAccounts(userAccount.uid, account.uid)) {
                log.warn("User attempted to change account for user uid: $uid from account uid: ${userAccount.uid} to account uid: ${account.uid}")
                throw IllegalAccessException("Insufficient permissions to change account for user with uid: $uid")
            }
            switchAccount(userToUpdate, account)
        }

        if (userToUpdate.disabled && !userDto.disabled && !userToUpdate.serviceUser && !userToUpdate.systemUser) {
            ensureCanAddActiveUser(account)
        }

        val previousOptIn = userToUpdate.marketingEmailsOptIn
        userToUpdate.firstName = userDto.firstName
        userToUpdate.lastName = userDto.lastName
        userToUpdate.disabled = userDto.disabled
        userToUpdate.accountId = account.id
        userDto.isConsentAccepted?.let { userToUpdate.isConsentAccepted = it }
        userDto.marketingEmailsOptIn?.let { userToUpdate.marketingEmailsOptIn = it }

        val savedUser = userRepository.update(userToUpdate)
        cacheClient.evictItem(cacheKeyForUserPermissions(userToUpdate.uid))
        val updatedUser = savedUser.toDto(account.uid, account.accountName)
        syncMailingListIfOptInChanged(updatedUser, account, previousOptIn)
        return updatedUser
    }

    @Transactional
    open suspend fun updateCurrentUser(uid: UUID, userDto: UpdateCurrentUserDto): UserDto {
        val userToUpdate = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")
        val account = accountRepository.findById(userToUpdate.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${userToUpdate.accountId} not found")

        val previousOptIn = userToUpdate.marketingEmailsOptIn
        userDto.firstName?.trim()?.let {
            require(it.isNotBlank()) { "First Name cannot be blank" }
            userToUpdate.firstName = it
        }
        userDto.lastName?.trim()?.let {
            require(it.isNotBlank()) { "Last Name cannot be blank" }
            userToUpdate.lastName = it
        }
        userDto.isConsentAccepted?.let { userToUpdate.isConsentAccepted = it }
        userDto.marketingEmailsOptIn?.let { userToUpdate.marketingEmailsOptIn = it }

        val savedUser = userRepository.update(userToUpdate)
        cacheClient.evictItem(cacheKeyForUserPermissions(uid))
        log.info("Updated profile for current user uid: $uid")
        val updatedUser = savedUser.toDto(account.uid, account.accountName)
        syncMailingListIfOptInChanged(updatedUser, account, previousOptIn)
        return updatedUser
    }

    private fun syncMailingListIfOptInChanged(user: UserDto, account: Account, previousOptIn: Boolean) {
        if (user.marketingEmailsOptIn != previousOptIn) {
            mailingListService.syncInBackground(user, account.appName)
        }
    }

    @Transactional
    open suspend fun getUserRoles(uid: UUID): UserRolesDto {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")

        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")

        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read user roles with uid: $uid from account: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read user roles with uid: $uid")
        }

        val assignedRoles = roleRepository.findRolesByUserUid(uid).map { it.toDto(account.uid) }
        val availableRoles = roleRepository.findAvailableRolesForUserUid(uid).map { it.toDto(account.uid) }
        return UserRolesDto(
            userUid = user.uid,
            assignedRoles = assignedRoles,
            availableRoles = availableRoles
        )
    }

    @Transactional
    open suspend fun getUserGroups(uid: UUID): UserGroupsDto {
        val user = userRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("User with uid $uid not found")

        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")

        if (!accessControlService.canViewAccount(account.uid)) {
            log.warn("User attempted to read user groups with uid: $uid from account: ${account.uid}")
            throw IllegalAccessException("Insufficient permissions to read user groups with uid: $uid")
        }

        val assignedGroups = groupRepository.findGroupsByUserUid(uid).map { it.toDto(account.uid) }
        val availableGroups = groupRepository.findAvailableGroupsForUserUid(uid).map { it.toDto(account.uid) }
        return UserGroupsDto(
            userUid = user.uid,
            assignedGroups = assignedGroups,
            availableGroups = availableGroups
        )
    }

    @Transactional
    open suspend fun unassignRoleFromUser(userUid: UUID, roleUid: UUID): Long {
        val (user, userAccount) = getUserAndAccount(userUid)
        val (role, roleAccount) = getRoleAndAccount(roleUid)

        if (userAccount.uid != roleAccount.uid) {
            log.warn("User attempted to unassign role uid: $roleUid from account uid: ${roleAccount.uid} for user account uid: ${userAccount.uid}")
            throw IllegalArgumentException("Role account does not match user's account")
        }

        if (!accessControlService.canManageUsersInAccount(userAccount.uid)) {
            log.warn("User attempted to unassign role from user uid: $userUid in account uid: ${userAccount.uid}")
            throw IllegalAccessException("Insufficient permissions to unassign role from user with uid: $userUid")
        }

        if (user.systemUser && role.systemRole)
            throw IllegalArgumentException("Cannot unassign system role from system user")

        val result = userRoleRepository.unassignRoleFromUser(roleUid, userUid)
        cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
        return result
    }

    /**
     * Assigns role to user without permission check.
     * Used during registration API call.
     */
    @Transactional
    open suspend fun assignRoleToUserIgnorePermissions(userUid: UUID, roleUid: UUID): UserRole {
        val (user, userAccount) = getUserAndAccount(userUid)
        val (role, roleAccount) = getRoleAndAccount(roleUid)

        if (userAccount.uid != roleAccount.uid) {
            log.warn("Role uid: $roleUid from account uid: ${roleAccount.uid} does not match user account uid: ${userAccount.uid}")
            throw IllegalArgumentException("Role account does not match user's account")
        }

        val existingRole = userRoleRepository.findByUserIdAndRoleId(user.id, role.id)
        val result = existingRole ?: userRoleRepository.save(
            UserRole(userId = user.id, roleId = role.id)
        ).also { assignDefaultRolesIfOwnerRoles(user, listOf(role.id)) }
        cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
        return result
    }

    /**
     * Assigns role to user with permission check.
     * Used when called by authenticated user (e.g. via RoleController, UserController).
     */
    @Transactional
    open suspend fun assignRoleToUser(userUid: UUID, roleUid: UUID): UserRole {
        val (_, userAccount) = getUserAndAccount(userUid)
        val (_, roleAccount) = getRoleAndAccount(roleUid)

        if (userAccount.uid != roleAccount.uid) {
            log.warn("User attempted to assign role uid: $roleUid from account uid: ${roleAccount.uid} to user account uid: ${userAccount.uid}")
            throw IllegalArgumentException("Role account does not match user's account")
        }

        if (!accessControlService.canManageUsersInAccount(userAccount.uid)) {
            log.warn("User attempted to assign role to user uid: $userUid in account uid: ${userAccount.uid}")
            throw IllegalAccessException("Insufficient permissions to assign role to user with uid: $userUid")
        }

        return assignRoleToUserIgnorePermissions(userUid, roleUid)
    }

    @Transactional
    open suspend fun assignRolesByUids(userUid: UUID, roleUids: List<UUID>) {
        if (roleUids.isEmpty()) {
            return
        }

        val user = userRepository.findByUid(userUid)
            ?: throw ObjectNotFoundException("User with uid $userUid not found")

        val userRolesToAssign = roleRepository.findByUidIn(roleUids).mapNotNull { role ->
            val isRoleExist = userRoleRepository.findByUserIdAndRoleId(user.id, role.id) != null
            return@mapNotNull if (isRoleExist) null
            else return@mapNotNull UserRole(userId = user.id, roleId = role.id)
        }

        if (userRolesToAssign.isNotEmpty()) {
            userRoleRepository.saveAll(userRolesToAssign).collect {}
            assignDefaultRolesIfOwnerRoles(user, userRolesToAssign.map { it.roleId })
            cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
            log.info("Assigned ${userRolesToAssign.size} role(s) to user $userUid")
        }
    }

    private suspend fun assignDefaultRolesIfOwnerRoles(user: User, assignedRoleIds: List<Long>) {
        if (roleRepository.anyGrantsAccountOwner(assignedRoleIds)) {
            roleRepository.assignDefaultRolesToUser(user.id)
            log.info("Assigned default roles to account owner ${user.uid}")
        }
    }

    @Transactional
    open suspend fun addUserToGroup(userUid: UUID, groupUid: UUID): UserGroup {
        val (user, userAccount) = getUserAndAccount(userUid)
        val (group, groupAccount) = getGroupAndAccount(groupUid)

        if (userAccount.uid != groupAccount.uid) {
            log.warn("User attempted to add user uid: $userUid to group uid: $groupUid from account uid: ${groupAccount.uid}")
            throw IllegalArgumentException("Group account does not match user's account")
        }

        if (!accessControlService.canManageUsersInAccount(userAccount.uid)) {
            log.warn("User attempted to add user uid: $userUid to group in account uid: ${userAccount.uid}")
            throw IllegalAccessException("Insufficient permissions to add user to group for uid: $userUid")
        }

        val result = userGroupRepository.save(UserGroup(userId = user.id, groupId = group.id))
        cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
        return result
    }

    @Transactional
    open suspend fun removeUserFromGroup(userUid: UUID, groupUid: UUID): Long {
        val (_, userAccount) = getUserAndAccount(userUid)
        val (_, groupAccount) = getGroupAndAccount(groupUid)

        if (userAccount.uid != groupAccount.uid) {
            log.warn("User attempted to remove user uid: $userUid from group uid: $groupUid in account uid: ${groupAccount.uid}")
            throw IllegalArgumentException("Group account does not match user's account")
        }

        if (!accessControlService.canManageUsersInAccount(userAccount.uid)) {
            log.warn("User attempted to remove user uid: $userUid from group in account uid: ${userAccount.uid}")
            throw IllegalAccessException("Insufficient permissions to remove user from group for uid: $userUid")
        }

        val result = userGroupRepository.removeUserFromGroup(userUid, groupUid)
        cacheClient.evictItem(cacheKeyForUserPermissions(userUid))
        return result
    }

    private suspend fun getEffectivePermissionsForUser(userUid: UUID): UserEffectivePermissionsDto {
        val user = userRepository.findByUid(userUid)
            ?: throw ObjectNotFoundException("User with uid $userUid not found")
        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with id ${user.accountId} not found")
        val billingState = accountBillingStateRepository.findByAccountId(account.id)
            ?: throw ObjectNotFoundException("Billing state for account ${account.id} not found")
        val billingStateDto = billingState.toBillingStateDto()
        val parentAccount = accountRepository.findParentAccount(account.id)
        if (user.disabled || account.disabled) {
            return UserEffectivePermissionsDto(
                userUid = user.uid,
                userEmail = user.email,
                firstName = user.firstName,
                lastName = user.lastName,
                disabled = true,
                username = user.username,
                accountUid = account.uid,
                accountName = account.accountName,
                lastPaymentStatus = billingState.lastPaymentStatus?.name,
                permissions = emptyList(),
                billingState = billingStateDto,
                parentAccountUid = parentAccount?.uid,
                parentAccountName = parentAccount?.accountName,
                accountRegion = account.region.name,
                regionRestrictedAccess = user.regionRestrictedAccess,
            )
        }

        val permissions = userRepository.findPermissionsByUserId(user.id)
            .filter { billingState.canPerformBillableOperations || !it.billable }
            .map { permission ->
                UserPermissionsDto(
                    permissionUid = permission.uid,
                    permissionCode = permission.code
                )
            }
        log.info("Found $permissions permissions for user with uid $userUid")
        val topRole = userRepository.getTopUserRole(user.id)
            ?.let { RoleSummaryDto(uid = it.uid, name = it.name) }
        return UserEffectivePermissionsDto(
            userUid = user.uid,
            userEmail = user.email,
            firstName = user.firstName,
            lastName = user.lastName,
            disabled = user.disabled,
            username = user.username,
            accountUid = account.uid,
            accountName = account.accountName,
            lastPaymentStatus = billingState.lastPaymentStatus?.name,
            permissions = permissions,
            billingState = billingStateDto,
            topRole = topRole,
            parentAccountUid = parentAccount?.uid,
            parentAccountName = parentAccount?.accountName,
            accountRegion = account.region.name,
            regionRestrictedAccess = user.regionRestrictedAccess,
        )
    }

    private suspend fun getEffectivePermissionsForPublicToken(publicToken: String): UserEffectivePermissionsDto {
        val tokenDetails = publicTokenStorage.getByToken(publicToken)
            ?: throw IllegalAccessException("Permission denied: token is invalid")
        val accountUid = requireNotNull(tokenDetails.accountUid) { "Token has no accountUid" }
        val billingState = accountBillingStateRepository.findByAccountUid(accountUid)
            ?: throw ObjectNotFoundException("Billing state for account $accountUid not found")
        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        val disabled = account.disabled || tokenDetails.disabled
        val parentAccount = accountRepository.findParentAccount(account.id)
        return UserEffectivePermissionsDto(
            userUid = requireNotNull(tokenDetails.userUid ?: tokenDetails.createdByUid) { "Token has no userUid or createdByUid" },
            userEmail = "anonymous",
            username = "Anonymous User",
            accountUid = accountUid,
            accountName = tokenDetails.accountName ?: "",
            lastPaymentStatus = billingState.lastPaymentStatus?.name,
            permissions = if (disabled) { emptyList() } else  tokenDetails.permissionsAllowed.map {
                UserPermissionsDto(permissionCode = it.permissionCode, permissionUid = it.permissionUid)
            },
            disabled = disabled,
            billingState = billingState.toBillingStateDto(),
            parentAccountUid = parentAccount?.uid,
            parentAccountName = parentAccount?.accountName,
            additionalRestrictions = tokenDetails.toAdditionalRestrictions(),
        )
    }

    private fun PublicTokenRecord.toAdditionalRestrictions(): Map<String, Any>? = buildMap {
        caseCode?.let { put(RESTRICTION_CASE_CODE, it) }
        filePaths.takeIf { it.isNotEmpty() }?.let { put(RESTRICTION_FILE_PATHS, it) }
    }.ifEmpty { null }

    @Transactional
    open suspend fun getUserEffectivePermissionsSecured(userUid: UUID?): UserEffectivePermissionsDto {
        if (userUid != null) {
            val (_, account) = getUserAndAccount(userUid)
            if (!accessControlService.canManageUsersInAccount(account.uid)) {
                log.warn("User ${userSecurityContext.getCurrentUserUid()}  attempted to read effective permissions for user uid: $userUid in account uid: ${account.uid}")
                throw IllegalAccessException("Insufficient permissions to read effective permissions for user with uid: $userUid")
            }
        }
        return this.getUserEffectivePermissions(userUid)
    }

    @Transactional
    open suspend fun getUserEffectivePermissions(userUid: UUID? = null, publicToken: String? = null): UserEffectivePermissionsDto {
        val startTime = System.currentTimeMillis()
        val cacheKey = cacheKeyForUserPermissions(userUid?.toString() ?: publicToken ?: throw IllegalAccessException("Token is invalid"))
        cacheClient.getItem(cacheKey, UserEffectivePermissionsDto::class.java)?.let {
            cacheHitCounter.increment()
            log.info("Elapsed time for fetching CACHED permissions for user with uid ${userUid ?: "Anonymous"}: ${System.currentTimeMillis() - startTime} ms")
            return it
        }
        cacheMissCounter.increment()
        val permissionsDto = when {
            userUid == null && publicToken != null ->  this.getEffectivePermissionsForPublicToken(publicToken)
            userUid != null -> this.getEffectivePermissionsForUser(userUid)
            else -> throw IllegalAccessException("Security context does not contain user information")
        }

        cacheClient.putItem(cacheKey, permissionsDto)
        log.info("Elapsed time for fetching permissions for user with uid $userUid: ${System.currentTimeMillis() - startTime} ms")
        return permissionsDto
    }

    suspend fun getUserAndAccount(userUid: UUID): Pair<User, Account> {
        val user = userRepository.findByUid(userUid)
            ?: throw ObjectNotFoundException("User with uid $userUid not found")
        val account = accountRepository.findById(user.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${user.accountId} not found")
        return user to account
    }

    suspend fun getGroupAndAccount(groupUid: UUID): Pair<Group, Account> {
        val group = groupRepository.findByUid(groupUid)
            ?: throw ObjectNotFoundException("Group with uid $groupUid not found")
        val account = accountRepository.findById(group.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${group.accountId} not found")
        return group to account
    }

    suspend fun getRoleAndAccount(roleUid: UUID): Pair<Role, Account> {
        val role = roleRepository.findByUid(roleUid)
            ?: throw ObjectNotFoundException("Role with uid $roleUid not found")
        val account = accountRepository.findById(role.accountId)
            ?: throw ObjectNotFoundException("Account with uid ${role.accountId} not found")
        return role to account
    }
}
