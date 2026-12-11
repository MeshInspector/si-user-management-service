package com.adalisk.services.statuspage

import java.util.concurrent.ConcurrentHashMap

class InMemoryStatusPageOverrideStorage : StatusPageOverrideStorage {
    private val overrides = ConcurrentHashMap<String, StatusPageOverride>()

    fun clear() = overrides.clear()

    override suspend fun findAll(): List<StatusPageOverride> = overrides.values.toList()

    override suspend fun put(override: StatusPageOverride) {
        overrides[override.checkId] = override
    }

    override suspend fun delete(checkId: String) {
        overrides.remove(checkId)
    }

    override suspend fun deleteAll() = clear()
}
