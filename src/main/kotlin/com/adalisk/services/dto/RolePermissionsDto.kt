package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class RolePermissionsDto(
    val roleUid: UUID,
    val assignedPermissions: List<PermissionDto> = emptyList(),
    val availablePermissions: List<PermissionDto> = emptyList(),
)