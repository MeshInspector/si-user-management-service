package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class AccountUsersLimitDto(
    val current: Long,
    val max: Int?,
)
