package com.adalisk.services.mapper

import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.entity.RoleTemplate
import java.util.UUID

fun RoleTemplate.toDto(): RoleTemplateDto {
    return RoleTemplateDto(
        uid = this.uid,
        roleName = this.roleName,
        roleDescription = this.roleDescription,
        autoAssignToUsers = this.autoAssignToUsers,
        autoAssignToGroups = this.autoAssignToGroups,
        autoUpgradePermissionList = this.autoUpgradePermissionList,
        systemRole = this.systemRole,
        defaultRole = this.defaultRole,
        disabled = this.disabled,
        appName = this.appName,
        planCode = this.planCode,
        clientEditable = this.clientEditable,
    )
}

fun RoleTemplateDto.toEntity(): RoleTemplate {
    return RoleTemplate(
        uid = this.uid ?: UUID.randomUUID(),
        roleName = this.roleName,
        roleDescription = this.roleDescription,
        autoAssignToUsers = this.autoAssignToUsers,
        autoAssignToGroups = this.autoAssignToGroups,
        autoUpgradePermissionList = this.autoUpgradePermissionList,
        systemRole = this.systemRole,
        defaultRole = this.defaultRole,
        disabled = this.disabled,
        appName = this.appName,
        planCode = this.planCode,
    )
}