package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class KeycloakUserLookupResponseDto(
    val uid: UUID,
    val email: String,
    val firstName: String,
    val lastName: String,
    val disabled: Boolean
)
