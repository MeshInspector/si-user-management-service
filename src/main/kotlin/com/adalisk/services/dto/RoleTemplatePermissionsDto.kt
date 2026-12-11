package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class RoleTemplatePermissionsDto(
    val assignedPermissions: List<PermissionDto> = emptyList(),
    val availablePermissions: List<PermissionDto> = emptyList(),
)