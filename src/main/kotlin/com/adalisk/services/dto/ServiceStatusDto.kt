package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.time.Instant

// TODO: status should check DB at elast, maybe other services
@Serdeable
data class ServiceStatusDto(
    val status: String = "UP",
    val application: String = "user-management",
    val timestamp: String = Instant.now().toString(),
    val message: String = "Service is running"
)
