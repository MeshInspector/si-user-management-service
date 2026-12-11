package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.time.Instant

const val LIMIT_EXCEEDED_CODE = "LIMIT_EXCEEDED"

@Serdeable
data class LimitExceededResponseDto(
    val status: Int,
    val error: String,
    val message: String,
    val path: String,
    val code: String = LIMIT_EXCEEDED_CODE,
    val limit: String,
    val max: Int,
    val current: Long,
    val timestamp: String = Instant.now().toString(),
)
