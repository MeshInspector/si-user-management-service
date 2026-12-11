package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class UserRolesDto(
    val userUid: UUID,
    val assignedRoles: List<RoleDto> = emptyList(),
    val availableRoles: List<RoleDto> = emptyList(),
)