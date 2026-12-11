package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class RegionRestrictedAccessUpdateDto(
    val regionRestrictedAccess: Boolean,
)
