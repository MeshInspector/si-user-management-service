package com.adalisk.services.limits

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.entity.Account
import com.adalisk.services.exceptions.LimitExceededException
import com.adalisk.services.repository.AccountRepository
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory

@Singleton
open class AccountLimitsEnforcer(
    private val accountLimitsService: AccountLimitsService,
    private val accountRepository: AccountRepository,
    private val userSecurityContext: UserSecurityContext,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open suspend fun ensureCanCreate(account: Account, limit: AccountLimit, countCurrent: suspend () -> Long) {
        if (userSecurityContext.isAuthenticatedRootAdmin()) return

        val max = try {
            accountLimitsService.getEffectiveLimitMap(account.uid)[limit]
        } catch (e: Exception) {
            log.warn("Account limits unavailable for account uid: ${account.uid}, skipping ${limit.key} check", e)
            return
        } ?: return

        accountRepository.lockById(account.id)
        val current = countCurrent()
        if (current >= max) {
            log.info("Account uid: ${account.uid} reached ${limit.key}: $current of $max")
            throw LimitExceededException(limit, max, current)
        }
    }
}
