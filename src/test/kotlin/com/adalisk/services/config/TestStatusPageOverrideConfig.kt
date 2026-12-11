package com.adalisk.services.config

import com.adalisk.services.statuspage.DynamoDbStatusPageOverrideStorage
import com.adalisk.services.statuspage.InMemoryStatusPageOverrideStorage
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Replaces
import jakarta.inject.Singleton

@Factory
class TestStatusPageOverrideConfig {

    @Singleton
    @Replaces(DynamoDbStatusPageOverrideStorage::class)
    fun inMemoryStatusPageOverrideStorage(): InMemoryStatusPageOverrideStorage = InMemoryStatusPageOverrideStorage()
}
