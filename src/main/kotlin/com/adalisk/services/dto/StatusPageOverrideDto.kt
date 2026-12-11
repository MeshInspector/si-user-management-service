package com.adalisk.services.dto

import com.adalisk.services.statuspage.StatusPageCheckStatus
import io.micronaut.serde.annotation.Serdeable
import java.time.Instant

@Serdeable
data class StatusPageOverrideRequestDto(
    val status: StatusPageCheckStatus,
    val message: String? = null,
)

@Serdeable
data class StatusPageOverrideDto(
    val checkId: String,
    val status: StatusPageCheckStatus,
    val message: String?,
    val updatedBy: String,
    val updatedAt: Instant,
)
