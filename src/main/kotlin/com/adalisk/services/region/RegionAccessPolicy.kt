package com.adalisk.services.region

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.AccountRegion
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import java.util.UUID

@Singleton
open class RegionAccessPolicy(
    private val userSecurityContext: UserSecurityContext,
    @Value("\${user-management.restricted-regions:US}") restrictedRegions: List<String>,
) {
    private val restrictedRegions: List<AccountRegion> =
        restrictedRegions.filter { it.isNotBlank() }.mapNotNull { AccountRegion.fromWire(it) }.distinct()

    open fun restrictedRegions(): List<AccountRegion> = restrictedRegions

    open fun isRestrictedRegion(region: AccountRegion): Boolean = region in restrictedRegions

    open fun excludedRegionsForQuery(): List<String> =
        if (userSecurityContext.isRegionRestricted() && restrictedRegions.isNotEmpty()) {
            restrictedRegions.map { it.name }
        } else {
            // An empty NOT IN () is invalid SQL; "" matches no region.
            listOf("")
        }

    open fun ownAccountUidForQuery(): UUID =
        if (userSecurityContext.isRegionRestricted()) userSecurityContext.getAccountUid() else UUID(0, 0)

    open fun canAccessRegion(region: AccountRegion): Boolean =
        !userSecurityContext.isRegionRestricted() || !isRestrictedRegion(region)
}
