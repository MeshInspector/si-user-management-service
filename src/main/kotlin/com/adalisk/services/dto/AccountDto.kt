package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import java.util.UUID

@Serdeable
data class AccountDto(
    @field:NotBlank(message = "Account Name cannot be blank")
    val accountName: String,
    val ownerUid: UUID? = null,
    val disabled: Boolean = false,
    val appName: AppName,
    val systemAccount: Boolean = false,
    val uid: UUID? = null,
    val billingState: AccountBillingStateDto? = null,
    val parentAccountUid: UUID? = null,
    val parentAccountName: String? = null,
    val region: String? = null,
)

@Serdeable
data class AccountStatusUpdateDto(
    val enabled: Boolean
)

@Serdeable
data class CurrentAccountUpdateDto(
    @field:NotBlank(message = "Account Name cannot be blank")
    val accountName: String
)
