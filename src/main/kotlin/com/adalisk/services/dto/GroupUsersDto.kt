package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class GroupUsersDto(
    val groupUid: UUID,
    val assignedUsers: List<UserDto> = emptyList(),
    val availableUsers: List<UserDto> = emptyList(),
)