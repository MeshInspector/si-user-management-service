package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import java.util.UUID

@Serdeable
data class PermissionDto(
    val uid: UUID? = null,
    @field:NotBlank(message = "Name cannot be blank")
    val name: String,
    @field:NotBlank(message = "Code cannot be blank")
    val code: String,
    val description: String? = null,
    val disabled: Boolean = false,
    val systemPermission: Boolean = false,
    val billable: Boolean = false,
)

@Serdeable
data class PermissionStatusUpdateDto(
    val enabled: Boolean
)
