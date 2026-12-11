package com.adalisk.services.mapper

import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.User
import java.util.UUID

fun User.toDto(externalAccountUid: UUID, accountName: String): UserDto = UserDto(
    uid = this.uid,
    firstName = this.firstName,
    lastName = this.lastName,
    email = this.email,
    disabled = this.disabled,
    accountUid = externalAccountUid,
    accountName = accountName,
    username = this.username,
    systemUser = this.systemUser,
    isConsentAccepted = this.isConsentAccepted,
    marketingEmailsOptIn = this.marketingEmailsOptIn,
    regionRestrictedAccess = this.regionRestrictedAccess,
)

fun UserDto.toEntity(externalAccountId: Long): User = User(
    uid = this.uid ?: UUID.randomUUID(),
    firstName = this.firstName,
    lastName = this.lastName,
    email = this.email,
    disabled = this.disabled,
    accountId = externalAccountId,
    username = this.username,
    isConsentAccepted = this.isConsentAccepted,
    marketingEmailsOptIn = this.marketingEmailsOptIn
)
