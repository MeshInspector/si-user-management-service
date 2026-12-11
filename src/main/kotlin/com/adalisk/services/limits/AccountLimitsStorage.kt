package com.adalisk.services.limits

import java.time.Instant
import java.util.UUID

data class AccountLimitsOverride(
    val limits: LimitLayer,
    val updatedBy: UUID?,
    val updatedAt: Instant?,
    val reason: String?,
)

interface AccountLimitsStorage {
    suspend fun getLayers(accountUid: UUID, planCode: String?): List<LimitLayer>
    suspend fun getOverride(accountUid: UUID): AccountLimitsOverride?
    suspend fun putOverride(accountUid: UUID, override: AccountLimitsOverride)
    suspend fun deleteOverride(accountUid: UUID)
}

const val DEFAULT_SCOPE = "DEFAULT"

fun accountScope(accountUid: UUID) = "ACCOUNT#$accountUid"

fun planScope(planCode: String) = "PLAN#${planCode.trim().lowercase()}"
