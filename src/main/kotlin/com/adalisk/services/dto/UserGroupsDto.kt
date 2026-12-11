package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class UserGroupsDto(
    val userUid: UUID,
    val assignedGroups: List<GroupDto> = emptyList(),
    val availableGroups: List<GroupDto> = emptyList(),
)