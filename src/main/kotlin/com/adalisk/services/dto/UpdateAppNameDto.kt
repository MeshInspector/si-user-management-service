package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank

@Serdeable
data class UpdateAppNameDto(
    @field:NotBlank(message = "appName cannot be blank")
    val appName: AppName
)