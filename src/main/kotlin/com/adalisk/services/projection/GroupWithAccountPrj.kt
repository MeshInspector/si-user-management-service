package com.adalisk.services.projection

import com.adalisk.services.dto.GroupDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import java.util.UUID

@Introspected
data class GroupWithAccountPrj(
    @MappedProperty(value = "group_uid")
    val groupUid: UUID,
    @MappedProperty(value = "group_name")
    val name: String,
    val disabled: Boolean,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
)

fun GroupWithAccountPrj.toDto(): GroupDto = GroupDto(
    name = name,
    accountUid = accountUid,
    disabled = disabled,
    uid = groupUid,
)
