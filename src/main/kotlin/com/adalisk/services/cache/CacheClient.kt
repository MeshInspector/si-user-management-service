package com.adalisk.services.cache

const val DEFAULT_TTL_DELTA: Long = 60 * 60 * 2  /** TTL = 2 hours **/

interface CacheClient {
    suspend fun <T : Any> putItem(id: String, item: T, ttl: Long = DEFAULT_TTL_DELTA): Boolean

    suspend fun <T : Any> getItem(id: String, clazz: Class<T>): T?

    suspend fun evictItem(id: String): Boolean

    suspend fun bulkEvict(ids: List<String>): Boolean

    suspend fun ping()
}