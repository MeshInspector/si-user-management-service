package com.adalisk.services.statuspage

import io.micronaut.serde.annotation.Serdeable
import java.time.Instant

@Serdeable
enum class StatusPageCheckStatus { OPERATIONAL, PARTIALLY_AVAILABLE, OUT_OF_SERVICE }

data class StatusPageOverride(
    val checkId: String,
    val status: StatusPageCheckStatus,
    val message: String?,
    val updatedBy: String,
    val updatedAt: Instant,
)

interface StatusPageOverrideStorage {
    suspend fun findAll(): List<StatusPageOverride>
    suspend fun put(override: StatusPageOverride)
    suspend fun delete(checkId: String)
    suspend fun deleteAll()
}
