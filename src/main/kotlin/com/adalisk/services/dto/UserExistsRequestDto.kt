package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank

@Serdeable
data class UserExistsRequestDto(
    @field:NotBlank(message = "Email cannot be blank")
    val email: String
)
