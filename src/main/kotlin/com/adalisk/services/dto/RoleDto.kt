package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.util.UUID

@Serdeable
data class RoleDto(
    val uid: UUID? = null,
    @field:NotBlank(message = "Name cannot be blank")
    val name: String,
    @field:NotNull(message = "Account ID cannot be null")
    val accountUid: UUID,
    val disabled: Boolean = false,
    val code: String? = name,
    val description: String? = null,
    val systemRole: Boolean = false, // only for get queries
    val autoAssignToUsers: Boolean = false,
    val autoAssignToGroups: Boolean = false,
    val autoUpgradePermissionList: Boolean = false,
    val priority: Int = 0,
    val clientEditable: Boolean = true,
)

@Serdeable
data class RoleSummaryDto(
    val uid: UUID,
    val name: String,
)

@Serdeable
data class RoleStatusUpdateDto(
    val enabled: Boolean
)

@Serdeable
data class RoleExtendedDto(
    val uid: UUID,
    val name: String,
    val accountUid: UUID,
    val accountName: String,
    val disabled: Boolean = false,
    val systemRole: Boolean = false, // only for get queries
    val permissions: List<String> = emptyList(),
    val roleTemplateUid: UUID? = null,
    val roleTemplateName: String? = null,
    val priority: Int = 0,
    val clientEditable: Boolean = true,
)


@Serdeable
data class RoleWithTemplateDto(
    val uid: UUID? = null,
    val name: String,
    val accountUid: UUID,
    val disabled: Boolean = false,
    val code: String? = name,
    val description: String? = null,
    val systemRole: Boolean = false, // only for get queries
    val autoAssignToUsers: Boolean = false,
    val autoAssignToGroups: Boolean = false,
    val autoUpgradePermissionList: Boolean = false,
    val roleTemplateUid: UUID? = null,
    val roleTemplateName: String? = null,
    val priority: Int = 0,
    val clientEditable: Boolean = true,
)
