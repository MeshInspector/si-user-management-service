package com.adalisk.services.auth

import io.micronaut.security.annotation.Secured

typealias PermissionsAllowed = Secured

object Permission {
    const val ROOT_ADMIN = "root_admin"
    const val ACCOUNT_ADMIN = "account_admin"
    const val ACCOUNT_OWNER = "account_owner"
    const val CASES_READ = "cms_cases_read"
    const val CASES_WRITE = "cms_cases_write"
    const val VIEW_ALL_ACCOUNT_CASES = "view_all_account_cases"
    const val MANAGE_SUB_ACCOUNTS = "manage_sub_accounts"
    const val MANAGE_WEBHOOK_CONFIGURATIONS = "manage_webhook_configurations"
    const val MANAGE_REGIONS = "can_manage_regions"
}
