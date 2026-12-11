package com.adalisk.services.projection

import com.adalisk.services.dto.EntityPaginatedResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.UsersListItemDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import io.micronaut.data.model.Page
import java.time.OffsetDateTime
import java.util.UUID

@Introspected
data class UserWithRolesAccountPrj(
    @MappedProperty(value = "user_uid")
    val userUid: String,
    @MappedProperty(value = "first_name")
    val firstName: String,
    @MappedProperty(value = "last_name")
    val lastName: String,
    val email: String,
    val disabled: Boolean,
    @MappedProperty(value = "account_name")
    val accountName: String,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
    @MappedProperty(value = "role_names")
    val roleNames: List<String> = emptyList(),
    @MappedProperty(value = "system_user")
    val systemUser: Boolean,
    @MappedProperty(value = "created_when")
    val createdWhen: OffsetDateTime
)

fun Page<UserWithRolesAccountPrj>.toPaginatedResponse(): PaginatedResponse<UsersListItemDto> = EntityPaginatedResponse(
    this.content.map { user ->
        UsersListItemDto(
            uid = user.userUid,
            firstName = user.firstName,
            lastName = user.lastName,
            email = user.email,
            disabled = user.disabled,
            accountName = user.accountName,
            accountUid = user.accountUid,
            systemUser = user.systemUser,
            createdAt = user.createdWhen,
            roles = user.roleNames,
        )
    }, this.totalSize,
    this.pageNumber,
    this.size
)
