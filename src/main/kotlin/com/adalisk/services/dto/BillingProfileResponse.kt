package com.adalisk.services.dto

import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.BillingPlanStatus
import io.micronaut.serde.annotation.Serdeable
import java.math.BigDecimal
import java.util.UUID

@Serdeable
data class BillingProfileResponse(
    val accountUid: UUID,
    val chargebeeCustomerId: String?,
    val currentPlanCode: String,
    val currentPlanStatus: BillingPlanStatus,
    val accessStatus: AccessStatus,
    val currentBalance: BigDecimal,
    val canPerformBillableOperations: Boolean,
)
