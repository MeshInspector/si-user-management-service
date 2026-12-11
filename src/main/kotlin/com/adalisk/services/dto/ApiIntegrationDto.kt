package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.Size
import java.util.UUID

@Serdeable
data class CreateApiIntegrationDto(
    @field:Size(max = 255, message = "Name is too long")
    val name: String? = null,
)

@Serdeable
data class ApiIntegrationDto(
    val userUid: UUID,
    val accountUid: UUID,
    val roleUid: UUID,
    val roleName: String,
    val name: String,
    val email: String,
)
