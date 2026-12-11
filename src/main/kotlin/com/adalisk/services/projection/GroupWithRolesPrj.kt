package com.adalisk.services.projection

import com.adalisk.services.dto.GroupsWithRolesListDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import java.util.UUID

@Introspected
data class GroupWithRolesPrj(
    @MappedProperty(value = "group_uid")
    val groupUid: String,
    @MappedProperty(value = "group_name")
    val name: String,
    val disabled: Boolean,
    @MappedProperty(value = "account_name")
    val accountName: String,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
    @MappedProperty(value = "role_name")
    val roleName: String? = null,
    @MappedProperty(value = "role_uid")
    val roleUid: UUID? = null
)

fun List<GroupWithRolesPrj>.toGroupList(): GroupsWithRolesListDto {
    val groupedGroups = this.groupBy { it.groupUid }.map { entry ->
        val group = entry.value.first()
        val roles: List<String> = entry.value
            .mapNotNull { role -> role.roleName?.takeIf { it.isNotEmpty() } }
        GroupsWithRolesListDto.GroupRolesDto(
            uid = group.groupUid,
            name = group.name,
            disabled = group.disabled,
            accountName = group.accountName,
            accountUid = group.accountUid,
            roles = roles
        )
    }
    return GroupsWithRolesListDto(groupedGroups)
}
