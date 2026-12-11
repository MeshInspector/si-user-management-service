package com.adalisk.services.dto

import com.adalisk.services.limits.AccountLimit
import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class AccountLimitsDto(
    val maxUsersPerAccount: Int?,
    val maxRolesPerAccount: Int?,
    val maxGroupsPerAccount: Int?,
    val maxCasesPerAccountPerDay: Int?,
)

fun Map<AccountLimit, Int?>.toAccountLimitsDto() = AccountLimitsDto(
    maxUsersPerAccount = this[AccountLimit.MAX_USERS_PER_ACCOUNT],
    maxRolesPerAccount = this[AccountLimit.MAX_ROLES_PER_ACCOUNT],
    maxGroupsPerAccount = this[AccountLimit.MAX_GROUPS_PER_ACCOUNT],
    maxCasesPerAccountPerDay = this[AccountLimit.MAX_CASES_PER_ACCOUNT_PER_DAY],
)
