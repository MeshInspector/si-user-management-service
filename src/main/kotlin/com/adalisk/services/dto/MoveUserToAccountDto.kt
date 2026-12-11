package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class MoveUserToAccountDto(
    val accountUid: UUID,
    val roleUids: List<UUID> = emptyList(),
)
