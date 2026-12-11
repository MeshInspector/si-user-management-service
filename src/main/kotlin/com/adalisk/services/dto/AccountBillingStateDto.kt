package com.adalisk.services.dto

import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.BillingPlanStatus
import io.micronaut.serde.annotation.Serdeable
import java.math.BigDecimal
import java.time.OffsetDateTime

@Serdeable
data class AccountBillingStateDto(
    val planCode: String,
    val planName: String,
    val planExpiryDate: OffsetDateTime? = null,
    val billingPlanStatus: BillingPlanStatus,
    val accessStatus: AccessStatus,
    val canPerformBillableOperations: Boolean = false,
    val balanceSnapshot: BigDecimal = BigDecimal.ZERO,
)

fun AccountBillingState.toBillingStateDto() = AccountBillingStateDto(
    planCode = planCode,
    planName = planName,
    planExpiryDate = planExpiryDate,
    billingPlanStatus = billingPlanStatus,
    accessStatus = accessStatus,
    canPerformBillableOperations = canPerformBillableOperations,
    balanceSnapshot = balanceSnapshot,
)
