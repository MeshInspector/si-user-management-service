package com.adalisk.services.cache

import jakarta.inject.Singleton

@Singleton
class NoOpCacheClient : CacheClient {
    override suspend fun <T : Any> putItem(id: String, item: T, ttl: Long): Boolean {
        return true
    }

    override suspend fun <T : Any> getItem(id: String, clazz: Class<T>): T? {
        return null
    }

    override suspend fun evictItem(id: String): Boolean {
        return true
    }

    override suspend fun bulkEvict(ids: List<String>): Boolean {
        return true
    }

    override suspend fun ping() {}
}
