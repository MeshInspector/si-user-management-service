package com.adalisk.services.config

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.cache.DynamoDbCacheClient
import com.adalisk.services.cache.NoOpCacheClient
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Replaces
import jakarta.inject.Singleton

@Factory
class TestCacheConfig {

    @Singleton
    @Replaces(DynamoDbCacheClient::class)
    fun mockCacheClient(): CacheClient {
        return NoOpCacheClient()
    }
}