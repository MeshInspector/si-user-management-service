package com.adalisk.services.service

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.AccountBillingStateDto
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AccountRelation
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.AccountHierarchy
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.User
import java.math.BigDecimal
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.mapper.toDto
import com.adalisk.services.mapper.toEntity
import com.adalisk.services.projection.toPaginatedResponse
import com.adalisk.services.region.RegionAccessPolicy
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.data.model.Pageable
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime
import java.util.UUID

@Singleton
open class AccountService(
    private val accountRepository: AccountRepository,
    private val userRepository: UserRepository,
    private val groupRepository: GroupRepository,
    private val roleRepository: RoleRepository,
    private val rolePermissionRepository: RolePermissionRepository,
    private val userRoleRepository: UserRoleRepository,
    private val groupRoleRepository: GroupRoleRepository,
    private val userGroupRepository: UserGroupRepository,
    private val roleTemplateRepository: RoleTemplateRepository,
    private val roleService: RoleService,
    private val accessControlService: AccessControlService,
    private val regionAccessPolicy: RegionAccessPolicy,
    private val accountBillingStateRepository: AccountBillingStateRepository,
    private val accountHierarchyRepository: AccountHierarchyRepository,
    private val userSecurityContext: UserSecurityContext,
    private val cacheClient: CacheClient,
) {
    companion object {
        const val DEFAULT_ACCOUNT_OWNER_ID: Long = 1L
        const val DEFAULT_ACCOUNT_ID: Long = 1L
        const val DEFAULT_SUB_ACCOUNTS_PAGE_SIZE: Int = 100
    }

    private val log = LoggerFactory.getLogger(javaClass)

    suspend fun getAccountsWithOwner(
        pageable: Pageable,
        searchTerm: String?,
        appName: String?,
        relation: AccountRelation?,
    ): PaginatedResponse<AccountWithOwnerDto> {
        return accountRepository.findAllAccountsWithOwner(
            searchTerm,
            appName,
            null,
            relation?.name,
            regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery(),
            pageable
        ).toPaginatedResponse()
    }

    suspend fun getCurrentAccountSubAccounts(
        pageable: Pageable,
        searchTerm: String?,
    ): PaginatedResponse<AccountWithOwnerDto> = findSubAccounts(currentAccount().id, pageable, searchTerm)

    suspend fun getSubAccounts(
        accountUid: UUID,
        pageable: Pageable,
        searchTerm: String?,
    ): PaginatedResponse<AccountWithOwnerDto> {
        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        return findSubAccounts(account.id, pageable, searchTerm)
    }

    private suspend fun findSubAccounts(
        parentAccountId: Long?,
        pageable: Pageable,
        searchTerm: String?,
    ): PaginatedResponse<AccountWithOwnerDto> =
        accountRepository.findAllAccountsWithOwner(
            searchTerm,
            null,
            parentAccountId,
            AccountRelation.SUB.name,
            regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery(),
            if (pageable.isUnpaged) Pageable.from(0, DEFAULT_SUB_ACCOUNTS_PAGE_SIZE) else pageable
        ).toPaginatedResponse()

    suspend fun getAccountsByUids(uids: List<UUID>): List<AccountWithOwnerDto> {
        return accountRepository.findAccountsWithOwnerByUids(uids, regionAccessPolicy.excludedRegionsForQuery(), regionAccessPolicy.ownAccountUidForQuery()).map { it.toDto() }
    }

    suspend fun getRegionRestrictedAccountUids(): List<UUID> {
        val regions = regionAccessPolicy.restrictedRegions().map { it.name }
        if (regions.isEmpty()) return emptyList()
        return accountRepository.findUidsByRegionIn(regions)
    }

    suspend fun getAccountByUid(uid: UUID): AccountDto {
        if (!accessControlService.canViewAccount(uid) && !accessControlService.canViewSubAccount(uid)) {
            log.warn("User attempted to read account with uid: $uid")
            throw IllegalAccessException("Insufficient permissions to read account by uid: $uid")
        }
        return loadAccountDto(uid)
    }

    suspend fun getAccountByUserEmail(email: String): AccountDto {
        val user = userRepository.findOneByEmailIgnoreCase(email)
            ?: throw ObjectNotFoundException("User with email $email not found")
        val accountUid = accountRepository.findById(user.accountId)?.uid
            ?: throw ObjectNotFoundException("Account with id ${user.accountId} not found")
        if (!accessControlService.isCurrentOrSubAccount(accountUid)) {
            log.warn("User attempted to resolve account $accountUid by user email")
            throw IllegalAccessException("Insufficient permissions to read account of user with email: $email")
        }
        return loadAccountDto(accountUid)
    }

    private suspend fun loadAccountDto(uid: UUID): AccountDto {
        val account = accountRepository.findByUidWithOwnerAndBilling(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")
        val billingState = if (account.planCode != null && account.planName != null && account.billingPlanStatus != null && account.accessStatus != null) {
            AccountBillingStateDto(
                planCode = account.planCode,
                planName = account.planName,
                planExpiryDate = account.planExpiryDate,
                billingPlanStatus = account.billingPlanStatus,
                accessStatus = account.accessStatus,
                canPerformBillableOperations = account.canPerformBillableOperations ?: false,
                balanceSnapshot = account.balanceSnapshot ?: BigDecimal.ZERO,
            )
        } else {
            null
        }
        return AccountDto(
            uid = account.accountUid,
            accountName = account.accountName,
            ownerUid = account.userUid,
            disabled = account.disabled,
            appName = account.appName,
            systemAccount = account.systemAccount ?: false,
            billingState = billingState,
            parentAccountUid = account.parentAccountUid,
            parentAccountName = account.parentAccountName,
            region = account.region.name,
        )
    }

    @Transactional
    open suspend fun createAccountForCurrentUser(accountDto: AccountDto): AccountDto {
        val currentUserUid = userSecurityContext.getCurrentUserUid()
        val ownerUid = accountDto.ownerUid ?: currentUserUid
        if (userSecurityContext.hasRootPermission()) {
            ensureRegionAssignable(AccountRegion.fromWire(accountDto.region) ?: AccountRegion.OTHER)
            val account = createAccount(accountDto)
            return assignAccountOwner(account, ownerUid)
        }
        if (ownerUid != currentUserUid) {
            throw IllegalArgumentException("Only the caller can be set as the owner of a sub-account")
        }
        return createSubAccount(accountDto, currentAccount(), ownerUid)
    }

    private suspend fun createSubAccount(accountDto: AccountDto, parent: Account, ownerUid: UUID?): AccountDto {
        val creator = currentUser()
        val account = createAccount(
            accountDto.copy(appName = parent.appName, systemAccount = false, region = parent.region.name)
        )
        accountHierarchyRepository.save(
            AccountHierarchy(parentAccountId = parent.id, childAccountId = account.id, createdBy = creator.id)
        )
        log.info("Created sub-account ${account.uid} under parent account ${parent.uid}")
        return assignAccountOwner(account, ownerUid).copy(
            parentAccountUid = parent.uid,
            parentAccountName = parent.accountName,
        )
    }

    private fun ensureRegionAssignable(region: AccountRegion) {
        if (userSecurityContext.isRegionRestricted() && regionAccessPolicy.isRestrictedRegion(region)) {
            log.warn("Region-restricted user attempted to create an account in region $region")
            throw IllegalAccessException("Region-restricted users cannot create accounts in region $region")
        }
    }

    private suspend fun currentUser(): User {
        val userUid = userSecurityContext.getCurrentUserUid()
            ?: throw IllegalAccessException("Sub-account creation requires a user token")
        return userRepository.findByUid(userUid)
            ?: throw ObjectNotFoundException("User with uid $userUid not found")
    }

    private suspend fun currentAccount(): Account {
        val accountUid = userSecurityContext.getAccountUid()
        return accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
    }

    @Transactional
    open suspend fun assignAccountOwner(account: Account, ownerUid: UUID?): AccountDto {
        val user = if (ownerUid == null) {
            userRepository.findById(DEFAULT_ACCOUNT_OWNER_ID)
        } else {
            userRepository.findByUid(ownerUid)
        }

        if (user?.id == null) {
            throw ObjectNotFoundException("User with uid $ownerUid not found")
        }

        account.accountOwnerId = user.id
        return accountRepository.update(account).toDto(user.uid)
    }

    @Transactional
    open suspend fun createAccount(accountDto: AccountDto): Account {
        val account = accountRepository.save(accountDto.toEntity())

        accountBillingStateRepository.save(
            AccountBillingState(
                accountId = account.id,
                planCode = BillingPlan.PlanCode.PAY_AS_YOU_GO,
                planName = BillingPlan.PlanName.PAY_AS_YOU_GO,
                billingPlanStatus = BillingPlanStatus.ACTIVE,
                accessStatus = AccessStatus.ACTIVE,
            )
        )

        createAccountInitialRoles(account)

        return account
    }

    @Transactional
    open suspend fun createAccountInitialRoles(account: Account) {
        val defaultTemplates = roleTemplateRepository.findDefaultTemplatesForApp(account.appName.name)
        defaultTemplates.forEach { template ->
            roleService.createFromTemplateUidForAccount(template.uid, account.id)
        }
    }

    @Transactional
    open suspend fun updateAccount(uid: UUID, account: AccountDto): AccountDto {
        val accountToUpdate = accountRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")

        accessControlService.ensureAccountRegionAccessible(uid)
        if (accountToUpdate.systemAccount) {
            throw IllegalArgumentException("Cannot update system account with uid $uid")
        }

        val newRegion = AccountRegion.fromWire(account.region) ?: accountToUpdate.region
        if (newRegion != accountToUpdate.region && userSecurityContext.isRegionRestricted()) {
            log.warn("Region-restricted user attempted to change region of account $uid to $newRegion")
            throw IllegalAccessException("Region-restricted users cannot change the region of an account")
        }

        val user = if (account.ownerUid == null) {
            userRepository.findById(DEFAULT_ACCOUNT_OWNER_ID)
        } else {
            userRepository.findByUid(account.ownerUid)
        }
        val updatedAccount = Account(
            id = accountToUpdate.id,
            uid = accountToUpdate.uid,
            accountName = account.accountName,
            accountOwnerId = user?.id ?: DEFAULT_ACCOUNT_OWNER_ID,
            disabled = account.disabled,
            appName = account.appName,
            region = newRegion,
            updatedWhen = OffsetDateTime.now(),
            createdWhen = accountToUpdate.createdWhen,
            createdBy = accountToUpdate.createdBy,
            systemAccount = false,
        )

        val savedAccount = accountRepository.update(updatedAccount)
        if (newRegion != accountToUpdate.region) {
            cacheClient.bulkEvict(
                userRepository.getUserUidsByAccountId(savedAccount.id).map { cacheKeyForUserPermissions(it) }
            )
            log.info("Region of account ${savedAccount.uid} changed from ${accountToUpdate.region} to $newRegion")
        }
        if (user != null && user.accountId == savedAccount.id && accountToUpdate.accountOwnerId != user.id) {
            roleRepository.assignDefaultRolesToUser(user.id)
            cacheClient.evictItem(cacheKeyForUserPermissions(user.uid))
            log.info("Owner of account ${savedAccount.uid} changed to ${user.uid}, assigned default roles")
        }
        return savedAccount.toDto(user?.uid ?: throw ObjectNotFoundException("Owner of the account with uid $uid not found"))
    }

    suspend fun isDeletable(account: Account): Boolean =
        !account.systemAccount && !accountHierarchyRepository.existsByParentAccountId(account.id)

    suspend fun deleteAccount(uid: UUID) {
        val account = accountRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")

        if (account.systemAccount) {
            throw IllegalArgumentException("Cannot delete system account with uid $uid")
        }

        if (accountHierarchyRepository.existsByParentAccountId(account.id)) {
            throw IllegalArgumentException("Cannot delete account with uid $uid because it has sub-accounts")
        }

        rolePermissionRepository.deleteByAccountId(account.id)
        userRoleRepository.deleteByAccountId(account.id)
        groupRoleRepository.deleteByAccountId(account.id)
        userGroupRepository.deleteByAccountId(account.id)
        groupRepository.deleteByAccountId(account.id)
        roleRepository.deleteByAccountId(account.id)
        userRepository.deleteByAccountId(account.id)
        accountRepository.delete(account)
        log.info("Deleted account with uid $uid")
    }

    @Transactional
    open suspend fun safeDeleteAccount(uid: UUID) {
        val account = accountRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")
        accessControlService.ensureAccountRegionAccessible(uid)

        if (userRepository.findByAccountId(account.id).any { it.id != account.accountOwnerId }) {
            throw IllegalArgumentException("Cannot delete user because this account has other users")
        }
        deleteAccount(uid)
    }

    @Transactional
    open suspend fun disableAccount(uid: UUID): AccountDto {
        return updateStatus(uid, false)
    }

    @Transactional
    open suspend fun updateStatus(uid: UUID, enabled: Boolean): AccountDto {
        val account = accountRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")
        accessControlService.ensureAccountRegionAccessible(uid)

        if (account.systemAccount) {
            throw IllegalArgumentException("Cannot change status of system account with uid $uid")
        }

        val owner = account.accountOwnerId?.let { userRepository.findById(it) }
        val updatedAccount = account.copy(
            disabled = !enabled,
            updatedWhen = OffsetDateTime.now(),
        )

        val savedAccount = accountRepository.update(updatedAccount)
        return savedAccount.toDto(owner?.uid)
    }

    @Transactional
    open suspend fun updateCurrentAccount(uid: UUID, accountName: String): AccountDto {
        val account = accountRepository.findByUid(uid)
            ?: throw ObjectNotFoundException("Account with uid $uid not found")

        if (account.systemAccount) {
            throw IllegalArgumentException("Cannot update system account with uid $uid")
        }

        val owner = account.accountOwnerId?.let { userRepository.findById(it) }
        val updatedAccount = account.copy(
            accountName = accountName,
            updatedWhen = OffsetDateTime.now(),
        )

        val savedAccount = accountRepository.update(updatedAccount)
        return savedAccount.toDto(owner?.uid)
    }

    @Transactional
    open suspend fun getAccountRoles(accountUid: UUID, pageable: Pageable, searchTerm: String?): PaginatedResponse<RoleExtendedDto> {
        if (!accountRepository.existsByUid(accountUid)) {
            throw ObjectNotFoundException("Account with uid $accountUid not found")
        }

        if (!accessControlService.canManageAccount(accountUid) && !accessControlService.canViewSubAccount(accountUid)) {
            log.warn("User attempted to read roles from account uid: $accountUid")
            throw IllegalAccessException("Insufficient permissions to read roles from account uid: $accountUid")
        }

        return roleService.getRoleListExtended(pageable, accountUid, searchTerm)
    }
}
