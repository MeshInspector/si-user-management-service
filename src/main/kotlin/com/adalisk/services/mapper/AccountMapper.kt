package com.adalisk.services.mapper

import com.adalisk.services.dto.AccountBillingStateDto
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.entity.Account
import com.adalisk.services.projection.AccountsWithOwnerPrj
import java.math.BigDecimal
import java.util.UUID

fun Account.toDto(ownerUid: UUID?, billingState: AccountBillingStateDto? = null): AccountDto = AccountDto(
    uid = this.uid,
    accountName = this.accountName,
    ownerUid = ownerUid,
    disabled = this.disabled,
    systemAccount = this.systemAccount,
    appName = this.appName,
    billingState = billingState,
    region = this.region.name,
)

fun AccountDto.toEntity(ownerId: Long? = null): Account = Account(
    uid = this.uid ?: UUID.randomUUID(),
    accountName = this.accountName,
    accountOwnerId = ownerId,
    disabled = this.disabled,
    appName = this.appName,
    region = AccountRegion.fromWire(this.region) ?: AccountRegion.OTHER,
)

fun AccountsWithOwnerPrj.toDto(): AccountWithOwnerDto = AccountWithOwnerDto(
    uid = this.accountUid.toString(),
    accountName = this.accountName,
    disabled = this.disabled,
    ownerUid = this.userUid,
    appName = this.appName,
    ownerFirstName = this.firstName ?: "",
    ownerLastName = this.lastName ?: "",
    ownerEmail = this.email ?: "Unknown",
    systemAccount = this.systemAccount ?: false,
    billingState = if (planCode != null && planName != null && billingPlanStatus != null && accessStatus != null) {
        AccountBillingStateDto(
            planCode = planCode,
            planName = planName,
            planExpiryDate = planExpiryDate,
            billingPlanStatus = billingPlanStatus,
            accessStatus = accessStatus,
            canPerformBillableOperations = canPerformBillableOperations ?: false,
            balanceSnapshot = balanceSnapshot ?: BigDecimal.ZERO,
        )
    } else {
        null
    },
    parentAccountUid = parentAccountUid,
    parentAccountName = parentAccountName,
    region = region.name,
)
