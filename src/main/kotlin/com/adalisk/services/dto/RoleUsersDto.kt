package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class RoleUsersDto(
    val roleUid: UUID,
    val assignedUsers: List<UserDto> = emptyList(),
    val availableUsers: List<UserDto> = emptyList(),
)