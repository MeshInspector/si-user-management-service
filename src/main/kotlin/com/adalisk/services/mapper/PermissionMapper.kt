package com.adalisk.services.mapper

import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.entity.Permission
import java.util.UUID

fun Permission.toDto(): PermissionDto = PermissionDto(
    uid = this.uid,
    name = this.name,
    code = this.code,
    description = this.description,
    disabled = this.disabled,
    systemPermission = this.systemPermission,
    billable = this.billable,
)

fun PermissionDto.toEntity(): Permission = Permission(
    uid = this.uid ?: UUID.randomUUID(),
    name = this.name,
    code = this.code,
    description = this.description,
    disabled = this.disabled,
    billable = this.billable,
)