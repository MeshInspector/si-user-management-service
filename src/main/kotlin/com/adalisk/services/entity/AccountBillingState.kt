package com.adalisk.services.entity

import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.MappedProperty
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.math.BigDecimal
import java.time.OffsetDateTime

@Serdeable
@MappedEntity(value = "account_billing_state")
data class AccountBillingState(
    @field:Id
    @field:MappedProperty(value = "account_id")
    val accountId: Long,

    @field:MappedProperty(value = "plan_code")
    val planCode: String,

    @field:MappedProperty(value = "plan_name")
    val planName: String,

    @field:MappedProperty(value = "plan_expiry_date")
    @field:TypeDef(type = DataType.TIMESTAMP)
    val planExpiryDate: OffsetDateTime? = null,

    @field:MappedProperty(value = "plan_status")
    val billingPlanStatus: BillingPlanStatus,

    @field:MappedProperty(value = "access_status")
    val accessStatus: AccessStatus,

    @field:MappedProperty(value = "can_perform_billable_operations")
    val canPerformBillableOperations: Boolean = false,

    @field:MappedProperty(value = "balance_snapshot")
    val balanceSnapshot: BigDecimal = BigDecimal.ZERO,

    @field:MappedProperty(value = "last_payment_status")
    val lastPaymentStatus: LastPaymentStatus? = null,

    @field:MappedProperty(value = "created_when")
    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    @field:MappedProperty(value = "updated_when")
    @field:TypeDef(type = DataType.TIMESTAMP)
    val updatedWhen: OffsetDateTime = OffsetDateTime.now(),
)
