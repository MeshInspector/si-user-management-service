package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class UserPermissionsDto(
    val permissionUid: UUID? = null,
    val permissionCode: String? = null
)
