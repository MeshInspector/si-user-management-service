package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class PermissionsListDto(
    val permissions: List<PermissionDto> = emptyList()
)