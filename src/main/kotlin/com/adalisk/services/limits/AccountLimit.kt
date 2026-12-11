package com.adalisk.services.limits

enum class AccountLimit(val key: String) {
    MAX_USERS_PER_ACCOUNT("maxUsersPerAccount"),
    MAX_ROLES_PER_ACCOUNT("maxRolesPerAccount"),
    MAX_GROUPS_PER_ACCOUNT("maxGroupsPerAccount"),
    MAX_CASES_PER_ACCOUNT_PER_DAY("maxCasesPerAccountPerDay");

    companion object {
        private val byKey = entries.associateBy { it.key }

        fun fromKey(key: String): AccountLimit? = byKey[key]
    }
}
