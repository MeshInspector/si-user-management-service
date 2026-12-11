package com.adalisk.services.config

import com.adalisk.services.limits.DynamoDbAccountLimitsStorage
import com.adalisk.services.limits.InMemoryAccountLimitsStorage
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Replaces
import jakarta.inject.Singleton

@Factory
class TestAccountLimitsConfig {

    @Singleton
    @Replaces(DynamoDbAccountLimitsStorage::class)
    fun inMemoryAccountLimitsStorage(): InMemoryAccountLimitsStorage = InMemoryAccountLimitsStorage()
}
