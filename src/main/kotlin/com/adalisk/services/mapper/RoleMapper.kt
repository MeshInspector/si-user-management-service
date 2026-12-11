package com.adalisk.services.mapper

import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RoleWithTemplateDto
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RoleTemplate
import java.util.UUID

fun Role.toDto(externalAccountUid: UUID): RoleDto = RoleDto(
    uid = this.uid,
    name = this.name,
    accountUid = externalAccountUid,
    disabled = this.disabled,
    description = this.description,
    systemRole = this.systemRole,
    autoAssignToUsers = this.autoAssignToUsers,
    autoAssignToGroups = this.autoAssignToGroups,
    autoUpgradePermissionList = this.autoUpgradePermissionList,
    priority = this.priority,
    clientEditable = this.clientEditable,
)

fun Role.toDtoWithTemplate(externalAccountUid: UUID, roleTemplate: RoleTemplate?): RoleWithTemplateDto = RoleWithTemplateDto(
    uid = this.uid,
    name = this.name,
    accountUid = externalAccountUid,
    disabled = this.disabled,
    description = this.description,
    systemRole = this.systemRole,
    autoAssignToUsers = this.autoAssignToUsers,
    autoAssignToGroups = this.autoAssignToGroups,
    autoUpgradePermissionList = this.autoUpgradePermissionList,
    roleTemplateUid = roleTemplate?.uid,
    roleTemplateName = roleTemplate?.roleName,
    priority = this.priority,
    clientEditable = this.clientEditable,
)

fun RoleDto.toEntity(externalAccountId: Long): Role = Role(
    uid = this.uid ?: UUID.randomUUID(),
    name = this.name,
    disabled = this.disabled,
    accountId = externalAccountId,
    description = this.description,
    autoAssignToUsers = this.autoAssignToUsers,
    autoAssignToGroups = this.autoAssignToGroups,
    autoUpgradePermissionList = this.autoUpgradePermissionList,
    priority = this.priority
)
