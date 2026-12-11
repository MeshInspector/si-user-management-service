package com.adalisk.services.dto

import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.BillingPlanStatus
import com.fasterxml.jackson.annotation.JsonInclude
import io.micronaut.serde.annotation.Serdeable
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Serdeable
@JsonInclude(JsonInclude.Include.ALWAYS)
data class AccountBillingSnapshotMessage(
    val accountUid: UUID,
    val planCode: String?,
    val planName: String?,
    val planExpiryDate: OffsetDateTime?,
    val billingPlanStatus: BillingPlanStatus,
    val accessStatus: AccessStatus,
    val canPerformBillableOperations: Boolean,
    val balanceSnapshot: BigDecimal,
    val updatedAt: OffsetDateTime,
    val lastPaymentStatus: String? = null
)