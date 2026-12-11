package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

@Serdeable
data class AccountWithOwnerDto(
    val uid: String,
    val accountName: String,
    val disabled: Boolean = false,
    val ownerUid: UUID? = null,
    val appName: AppName,
    val ownerFirstName: String = "",
    val ownerLastName: String = "",
    val ownerEmail: String,
    val systemAccount: Boolean,
    val billingState: AccountBillingStateDto? = null,
    val parentAccountUid: UUID? = null,
    val parentAccountName: String? = null,
    val region: String = AccountRegion.OTHER.name,
)