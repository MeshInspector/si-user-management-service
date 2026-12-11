package com.adalisk.services.projection

import com.adalisk.services.dto.EntityPaginatedResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleExtendedDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import io.micronaut.data.model.Page
import java.util.UUID

@Introspected
data class RolesExtendedPrj(
    @MappedProperty(value = "role_name")
    val roleName: String,
    @MappedProperty(value = "role_uid")
    val roleUid: UUID,
    val disabled: Boolean,
    @MappedProperty(value = "account_name")
    val accountName: String,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
    @MappedProperty(value = "permission_names")
    val permissionNames: List<String> = emptyList(),
    @MappedProperty(value = "system_role")
    val systemRole: Boolean = false,
    @MappedProperty(value = "role_template_uid")
    val roleTemplateUid: UUID? = null,
    @MappedProperty(value = "role_template_name")
    val roleTemplateName: String? = null,
    val priority: Int = 0,
    @MappedProperty(value = "client_editable")
    val clientEditable: Boolean = true,
)

fun Page<RolesExtendedPrj>.toPaginatedResponse(): PaginatedResponse<RoleExtendedDto> = EntityPaginatedResponse(
    this.content.map { role ->
        RoleExtendedDto(
            uid = role.roleUid,
            name = role.roleName,
            disabled = role.disabled,
            accountUid = role.accountUid,
            accountName = role.accountName,
            systemRole = role.systemRole,
            permissions = role.permissionNames,
            roleTemplateUid = role.roleTemplateUid,
            roleTemplateName = role.roleTemplateName,
            priority = role.priority,
            clientEditable = role.clientEditable,
        )
    },
    this.totalSize,
    this.pageNumber,
    this.size)
