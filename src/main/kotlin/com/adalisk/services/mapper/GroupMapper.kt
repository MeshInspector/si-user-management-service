package com.adalisk.services.mapper

import com.adalisk.services.dto.GroupDto
import com.adalisk.services.entity.Group
import java.util.UUID

fun Group.toDto(externalAccountUid: UUID): GroupDto = GroupDto(
    name = this.name,
    accountUid = externalAccountUid,
    disabled = this.disabled,
    uid = this.uid
)

fun GroupDto.toEntity(externalAccountId: Long): Group = Group(
    uid = this.uid ?: UUID.randomUUID(),
    name = this.name,
    accountId = externalAccountId,
    disabled = this.disabled
)
