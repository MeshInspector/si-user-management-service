package com.adalisk.services.limits

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class InMemoryAccountLimitsStorage : AccountLimitsStorage {
    private val defaultLayer = ConcurrentHashMap<AccountLimit, Int>()
    private val planLayers = ConcurrentHashMap<String, LimitLayer>()
    private val overrides = ConcurrentHashMap<UUID, AccountLimitsOverride>()

    @Volatile
    var failWith: Throwable? = null

    fun setDefault(layer: LimitLayer) {
        defaultLayer.clear()
        defaultLayer.putAll(layer)
    }

    fun setPlan(planCode: String, layer: LimitLayer) {
        planLayers[planScope(planCode)] = layer
    }

    fun clear() {
        defaultLayer.clear()
        planLayers.clear()
        overrides.clear()
        failWith = null
    }

    override suspend fun getLayers(accountUid: UUID, planCode: String?): List<LimitLayer> {
        failWith?.let { throw it }
        return listOf(
            overrides[accountUid]?.limits ?: emptyMap(),
            planCode?.let { planLayers[planScope(it)] } ?: emptyMap(),
            defaultLayer.toMap(),
        )
    }

    override suspend fun getOverride(accountUid: UUID): AccountLimitsOverride? {
        failWith?.let { throw it }
        return overrides[accountUid]
    }

    override suspend fun putOverride(accountUid: UUID, override: AccountLimitsOverride) {
        failWith?.let { throw it }
        overrides[accountUid] = override
    }

    override suspend fun deleteOverride(accountUid: UUID) {
        failWith?.let { throw it }
        overrides.remove(accountUid)
    }
}
