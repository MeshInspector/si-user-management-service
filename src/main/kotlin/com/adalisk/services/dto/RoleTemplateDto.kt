package com.adalisk.services.dto

import io.micronaut.core.annotation.Introspected
import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import java.util.UUID

@Serdeable
@Introspected
data class RoleTemplateDto(
    val uid: UUID? = null,

    @field:NotBlank(message = "Name cannot be blank")
    val roleName: String,
    val roleDescription: String? = null,
    val autoAssignToUsers: Boolean = false,
    val autoAssignToGroups: Boolean = false,
    val autoUpgradePermissionList: Boolean = false,
    val systemRole: Boolean = false,
    val defaultRole: Boolean = false,
    val disabled: Boolean = false,
    val appName: AppName? = null,
    val planCode: String? = null,
    val clientEditable: Boolean = true,
)

