package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotEmpty
import java.util.UUID

@Serdeable
data class AccountUidsRequestDto(
    @field:NotEmpty(message = "uids must not be empty")
    val uids: List<UUID>
)
