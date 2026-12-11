package com.adalisk.services.limits

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.AccountLimitsDto
import com.adalisk.services.dto.AccountLimitsOverrideRequestDto
import com.adalisk.services.dto.AccountLimitsOverrideResponseDto
import com.adalisk.services.dto.AccountUsersLimitDto
import com.adalisk.services.dto.toAccountLimitsDto
import com.adalisk.services.exceptions.ObjectNotFoundException
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.UserRepository
import jakarta.inject.Singleton
import java.time.Instant
import java.util.UUID

@Singleton
open class AccountLimitsService(
    private val storage: AccountLimitsStorage,
    private val accountRepository: AccountRepository,
    private val userRepository: UserRepository,
    private val accountBillingStateRepository: AccountBillingStateRepository,
    private val userSecurityContext: UserSecurityContext,
) {

    open suspend fun getEffectiveLimits(accountUid: UUID): AccountLimitsDto =
        getEffectiveLimitMap(accountUid).toAccountLimitsDto()

    open suspend fun getEffectiveLimitMap(accountUid: UUID): Map<AccountLimit, Int?> {
        ensureAccountExists(accountUid)
        val planCode = accountBillingStateRepository.findByAccountUid(accountUid)?.planCode
        return resolveLimits(storage.getLayers(accountUid, planCode))
    }

    open suspend fun getUsersLimit(accountUid: UUID): AccountUsersLimitDto {
        val account = accountRepository.findByUid(accountUid)
            ?: throw ObjectNotFoundException("Account with uid $accountUid not found")
        return AccountUsersLimitDto(
            current = userRepository.countActiveRegularUsersByAccountId(account.id),
            max = getEffectiveLimitMap(accountUid)[AccountLimit.MAX_USERS_PER_ACCOUNT],
        )
    }

    open suspend fun getOverride(accountUid: UUID): AccountLimitsOverrideResponseDto {
        ensureAccountExists(accountUid)
        return storage.getOverride(accountUid).toResponse(accountUid)
    }

    open suspend fun putOverride(accountUid: UUID, request: AccountLimitsOverrideRequestDto): AccountLimitsOverrideResponseDto {
        ensureAccountExists(accountUid)
        val override = AccountLimitsOverride(
            limits = request.limits.toLimitLayer(),
            updatedBy = userSecurityContext.getCurrentUserUid(),
            updatedAt = Instant.now(),
            reason = request.reason,
        )
        storage.putOverride(accountUid, override)
        return override.toResponse(accountUid)
    }

    open suspend fun deleteOverride(accountUid: UUID) {
        ensureAccountExists(accountUid)
        storage.deleteOverride(accountUid)
    }

    private suspend fun ensureAccountExists(accountUid: UUID) {
        if (!accountRepository.existsByUid(accountUid)) {
            throw ObjectNotFoundException("Account with uid $accountUid not found")
        }
    }

    private suspend fun AccountLimitsOverride?.toResponse(accountUid: UUID) = AccountLimitsOverrideResponseDto(
        override = this?.limits.orEmpty().mapKeys { it.key.key },
        updatedBy = this?.updatedBy,
        updatedAt = this?.updatedAt,
        reason = this?.reason,
        effective = getEffectiveLimits(accountUid),
    )

    private fun Map<String, Int>.toLimitLayer(): LimitLayer = entries.associate { (key, value) ->
        val limit = AccountLimit.fromKey(key) ?: throw IllegalArgumentException("Unknown limit: $key")
        require(value >= UNLIMITED) { "Limit $key must be $UNLIMITED (unlimited) or a non-negative number, got $value" }
        limit to value
    }
}
