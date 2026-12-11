package com.adalisk.services.service

import com.adalisk.services.auth.Permission
import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.region.RegionAccessPolicy
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.util.UUID

@Singleton
open class AccessControlService(
    private val userSecurityContext: UserSecurityContext,
    private val accountHierarchyRepository: AccountHierarchyRepository,
    private val accountRepository: AccountRepository,
    private val regionAccessPolicy: RegionAccessPolicy,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open suspend fun canAccessAccountRegion(accountUid: UUID): Boolean {
        if (!userSecurityContext.isRegionRestricted()) return true
        if (accountUid == userSecurityContext.getAccountUid()) return true
        val account = accountRepository.findByUid(accountUid) ?: return true
        return regionAccessPolicy.canAccessRegion(account.region)
    }

    open suspend fun ensureAccountRegionAccessible(accountUid: UUID) {
        if (!canAccessAccountRegion(accountUid)) {
            log.warn("Region-restricted user attempted to access account $accountUid")
            throw IllegalAccessException("Access to account $accountUid is restricted by region")
        }
    }

    open suspend fun canManageAccount(accountUid: UUID): Boolean {
        val currentAccountUid = userSecurityContext.getAccountUid()
        val hasRootPermission = userSecurityContext.hasRootPermission()
        val hasAccountAdminPermission = userSecurityContext.hasPermission(Permission.ACCOUNT_ADMIN)

        return when {
            hasRootPermission -> canAccessAccountRegion(accountUid)
            accountUid == currentAccountUid && hasAccountAdminPermission -> true
            else -> false
        }
    }

    open suspend fun canManageUsersInAccount(accountUid: UUID): Boolean {
        val currentAccountUid = userSecurityContext.getAccountUid()
        val hasRootPermission = userSecurityContext.hasRootPermission()
        val hasAccountAdminPermission = userSecurityContext.hasPermission(Permission.ACCOUNT_ADMIN)

        return when {
            hasRootPermission -> canAccessAccountRegion(accountUid)
            accountUid == currentAccountUid && hasAccountAdminPermission -> true
            else -> false
        }
    }

    open suspend fun canManageApiIntegrations(accountUid: UUID): Boolean {
        if (userSecurityContext.hasRootPermission()) return canAccessAccountRegion(accountUid)
        if (accountUid != userSecurityContext.getAccountUid()) return false

        return userSecurityContext.hasPermission(Permission.ACCOUNT_ADMIN)
    }

    open suspend fun canSwitchUserBetweenAccounts(currentAccountUid: UUID, targetAccountUid: UUID): Boolean =
        userSecurityContext.hasRootPermission() &&
            canAccessAccountRegion(currentAccountUid) &&
            canAccessAccountRegion(targetAccountUid)

    open suspend fun canViewAccount(accountUid: UUID): Boolean {
        val currentAccountUid = userSecurityContext.getAccountUid()
        val hasRootPermission = userSecurityContext.hasRootPermission()

        return when {
            hasRootPermission -> canAccessAccountRegion(accountUid)
            accountUid == currentAccountUid -> true
            else -> false
        }
    }

    open suspend fun isCurrentOrSubAccount(accountUid: UUID): Boolean {
        val currentAccountUid = userSecurityContext.getAccountUid()
        val isCurrentOrSub = accountUid == currentAccountUid ||
            accountHierarchyRepository.existsByParentAccountUidAndChildAccountUid(
                parentAccountUid = currentAccountUid,
                childAccountUid = accountUid,
            )
        return isCurrentOrSub && canAccessAccountRegion(accountUid)
    }

    open suspend fun canViewSubAccount(accountUid: UUID): Boolean {
        if (!userSecurityContext.hasPermission(Permission.MANAGE_SUB_ACCOUNTS)) return false

        return accountHierarchyRepository.existsByParentAccountUidAndChildAccountUid(
            parentAccountUid = userSecurityContext.getAccountUid(),
            childAccountUid = accountUid,
        ) && canAccessAccountRegion(accountUid)
    }
}
