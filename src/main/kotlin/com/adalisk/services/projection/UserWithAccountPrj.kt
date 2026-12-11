package com.adalisk.services.projection

import com.adalisk.services.dto.UserSummaryDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import java.util.UUID

@Introspected
data class UserWithAccountPrj(
    val id: Long,
    @MappedProperty(value = "user_uid")
    val userUid: UUID,
    @MappedProperty(value = "first_name")
    val firstName: String,
    @MappedProperty(value = "last_name")
    val lastName: String,
    val email: String,
    val disabled: Boolean,
    val username: String,
    @MappedProperty(value = "account_name")
    val accountName: String,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
    @MappedProperty(value = "system_user")
    val systemUser: Boolean
)

fun List<UserWithAccountPrj>.toSummaryDtoList(): List<UserSummaryDto> = this.map { user ->
    UserSummaryDto(
        uid = user.userUid,
        firstName = user.firstName,
        lastName = user.lastName,
        email = user.email,
        accountUid = user.accountUid,
        accountName = user.accountName,
        username = user.username,
        disabled = user.disabled,
        systemUser = user.systemUser
    )
}
