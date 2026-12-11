package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import java.util.UUID

@Serdeable
data class RegisterUserDto(
    @field:NotBlank(message = "Email Name cannot be blank")
    val email: String,
    val appName: AppName = AppName.MESHINSPECTOR,
    val firstName: String? = null,
    val lastName: String? = null,
    var accountUid: UUID? = null,
    val disabled: Boolean = false,
    val uid: UUID? = null,
    val username: String,
    val isConsentAccepted: Boolean = false,
    val marketingEmailsOptIn: Boolean = false,
    val roleUids: List<UUID> = emptyList(),
)

fun RegisterUserDto.toUserDto() = UserDto(
    firstName = this.firstName ?: "",
    lastName = this.lastName ?: "",
    email = this.email,
    accountUid = this.accountUid,
    disabled = this.disabled,
    uid = this.uid,
    username = this.username,
    isConsentAccepted = this.isConsentAccepted,
    marketingEmailsOptIn = this.marketingEmailsOptIn,
    roleUids = this.roleUids
)
