package com.adalisk.services.limits

import com.adalisk.services.dto.AccountLimitsDto
import com.adalisk.services.dto.toAccountLimitsDto
import com.adalisk.services.limits.AccountLimit.MAX_CASES_PER_ACCOUNT_PER_DAY
import com.adalisk.services.limits.AccountLimit.MAX_ROLES_PER_ACCOUNT
import com.adalisk.services.limits.AccountLimit.MAX_USERS_PER_ACCOUNT
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.reflect.full.memberProperties

class AccountLimitsResolutionTest {

    @Test
    fun accountLayerWinsOverPlanAndDefault() {
        val resolved = resolveLimits(
            listOf(mapOf(MAX_USERS_PER_ACCOUNT to 200), mapOf(MAX_USERS_PER_ACCOUNT to 100), mapOf(MAX_USERS_PER_ACCOUNT to 50))
        )

        assertEquals(200, resolved[MAX_USERS_PER_ACCOUNT])
    }

    @Test
    fun missingFieldFallsThroughToNextLayer() {
        val resolved = resolveLimits(
            listOf(mapOf(MAX_ROLES_PER_ACCOUNT to 20), emptyMap(), mapOf(MAX_USERS_PER_ACCOUNT to 50, MAX_ROLES_PER_ACCOUNT to 10))
        )

        assertEquals(50, resolved[MAX_USERS_PER_ACCOUNT])
        assertEquals(20, resolved[MAX_ROLES_PER_ACCOUNT])
    }

    @Test
    fun explicitUnlimitedOverridesLowerLayers() {
        val resolved = resolveLimits(
            listOf(mapOf(MAX_USERS_PER_ACCOUNT to UNLIMITED), mapOf(MAX_USERS_PER_ACCOUNT to 100), mapOf(MAX_USERS_PER_ACCOUNT to 50))
        )

        assertNull(resolved[MAX_USERS_PER_ACCOUNT])
    }

    @Test
    fun absentEverywhereIsUnlimited() {
        val resolved = resolveLimits(listOf(emptyMap()))

        assertNull(resolved[MAX_CASES_PER_ACCOUNT_PER_DAY])
        assertEquals(AccountLimit.entries.toSet(), resolved.keys)
    }

    @Test
    fun fromKeyMapsWireNames() {
        assertEquals(MAX_USERS_PER_ACCOUNT, AccountLimit.fromKey("maxUsersPerAccount"))
        assertNull(AccountLimit.fromKey("nope"))
    }

    @Test
    fun toAccountLimitsDtoMapsEveryEnumToItsField() {
        val values = AccountLimit.entries.associateWith { it.ordinal + 1 }

        val dto = values.toAccountLimitsDto()

        val properties = AccountLimitsDto::class.memberProperties.associateBy { it.name }
        AccountLimit.entries.forEach { limit ->
            assertEquals(values[limit], properties.getValue(limit.key).get(dto), limit.key)
        }
    }
}
