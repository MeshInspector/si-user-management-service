package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class RegionRestrictedAccountsDto(
    val accountUids: List<UUID> = emptyList(),
)
