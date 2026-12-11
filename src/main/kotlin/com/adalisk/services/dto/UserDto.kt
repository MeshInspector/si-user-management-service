package com.adalisk.services.dto

import io.micronaut.core.annotation.Introspected
import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.time.OffsetDateTime
import java.util.UUID

@Serdeable
data class UserDto(
    @field:NotBlank(message = "First Name cannot be blank")
    val firstName: String,
    @field:NotBlank(message = "Last Name cannot be blank")
    val lastName: String,
    @field:NotBlank(message = "Email Name cannot be blank")
    val email: String,
    var accountUid: UUID? = null,
    var accountName: String? = null,
    @field:NotBlank(message = "username cannot be blank")
    val username: String,
    val disabled: Boolean = false,
    val isConsentAccepted: Boolean = false,
    val marketingEmailsOptIn: Boolean = false,
    val systemUser: Boolean = false, // read-only field
    val uid: UUID? = null,
    val roleUids: List<UUID> = emptyList(),
    val regionRestrictedAccess: Boolean = false,
)

@Introspected
@Serdeable
data class UserSummaryDto(
    val uid: UUID,
    val firstName: String,
    val lastName: String,
    val email: String,
    val username: String,
    val disabled: Boolean,
    val systemUser: Boolean,
    val accountUid: UUID,
    val accountName: String,
)

@Serdeable
data class UpdateUserDto(
    @field:NotBlank(message = "First Name cannot be blank")
    val firstName: String,
    @field:NotBlank(message = "Last Name cannot be blank")
    val lastName: String,
    val disabled: Boolean = false,
    var accountUid: UUID? = null,
    val isConsentAccepted: Boolean? = null,
    val marketingEmailsOptIn: Boolean? = null,
)

@Serdeable
data class UpdateCurrentUserDto(
    @field:Size(max = 255, message = "First Name is too long")
    val firstName: String? = null,
    @field:Size(max = 255, message = "Last Name is too long")
    val lastName: String? = null,
    val isConsentAccepted: Boolean? = null,
    val marketingEmailsOptIn: Boolean? = null,
)

@Serdeable
data class UserStatusUpdateDto(
    val enabled: Boolean
)

@Introspected
@Serdeable
data class UsersListItemDto(
    val uid: String,
    val firstName: String,
    val lastName: String,
    val email: String,
    val disabled: Boolean,
    val accountName: String,
    val accountUid: UUID,
    val systemUser: Boolean,
    val createdAt: OffsetDateTime,
    val roles: List<String> = emptyList()
)
