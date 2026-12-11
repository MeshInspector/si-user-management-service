package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.time.Instant
import java.util.UUID

@Serdeable
data class AccountLimitsOverrideRequestDto(
    val limits: Map<String, Int>,
    val reason: String? = null,
)

@Serdeable
data class AccountLimitsOverrideResponseDto(
    val override: Map<String, Int>,
    val updatedBy: UUID? = null,
    val updatedAt: Instant? = null,
    val reason: String? = null,
    val effective: AccountLimitsDto,
)
