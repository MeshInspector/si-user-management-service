package com.adalisk.services.service

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.AccountBillingSnapshotMessage
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.LastPaymentStatus
import com.adalisk.services.exceptions.AccountNotFoundException
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.UserRepository
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime

@Singleton
open class AccountBillingStateService(
    private val accountRepository: AccountRepository,
    private val accountBillingStateRepository: AccountBillingStateRepository,
    private val userRepository: UserRepository,
    private val cacheClient: CacheClient,
    private val roleService: RoleService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    open suspend fun applySnapshot(message: AccountBillingSnapshotMessage) {
        val account = accountRepository.findByUid(message.accountUid)
            ?: throw AccountNotFoundException("Account not found for accountUid=${message.accountUid}, snapshot will be retried")

        val now = OffsetDateTime.now()
        val existing = accountBillingStateRepository.findByAccountId(account.id)
        val entity = AccountBillingState(
            accountId = account.id,
            planCode = message.planCode ?: BillingPlan.PlanCode.PAY_AS_YOU_GO,
            planName = message.planName ?: BillingPlan.PlanName.PAY_AS_YOU_GO,
            planExpiryDate = message.planExpiryDate,
            billingPlanStatus = message.billingPlanStatus,
            accessStatus = message.accessStatus,
            canPerformBillableOperations = message.canPerformBillableOperations,
            balanceSnapshot = message.balanceSnapshot,
            lastPaymentStatus = parseLastPaymentStatus(message.lastPaymentStatus),
            createdWhen = existing?.createdWhen ?: now,
            updatedWhen = now,
        )

        if (existing == null) {
            accountBillingStateRepository.save(entity)
        } else {
            accountBillingStateRepository.update(entity)
        }

        val previousPlanCode = existing?.planCode
        if (!entity.planCode.equals(previousPlanCode, ignoreCase = true)) {
            log.info("Account ${account.uid} plan changed from $previousPlanCode to ${entity.planCode}")
            roleService.deleteOtherPlanRolesFromAccount(account, entity.planCode)
            roleService.createPlanRolesForAccount(account, entity.planCode)
        }

        val cacheKeys = userRepository.getUserUidsByAccountId(account.id).map { cacheKeyForUserPermissions(it) }
        if (cacheKeys.isNotEmpty()) {
            cacheClient.bulkEvict(cacheKeys)
        }

        log.debug("Account billing snapshot applied for accountUid={}", message.accountUid)
    }

    private fun parseLastPaymentStatus(raw: String?): LastPaymentStatus? =
        LastPaymentStatus.entries.find { it.name == raw }
}