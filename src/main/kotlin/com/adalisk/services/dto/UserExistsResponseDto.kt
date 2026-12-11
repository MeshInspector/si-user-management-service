package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class UserExistsResponseDto(
    val exists: Boolean
)
