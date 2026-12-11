package com.adalisk.services.projection

import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.EntityPaginatedResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.mapper.toDto
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.MappedProperty
import io.micronaut.data.model.Page
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Introspected
data class AccountsWithOwnerPrj(
    @MappedProperty(value = "account_name")
    val accountName: String,
    @MappedProperty(value = "account_uid")
    val accountUid: UUID,
    @MappedProperty(value = "app_name")
    val appName: AppName,
    val region: AccountRegion = AccountRegion.OTHER,
    val disabled: Boolean,
    @MappedProperty(value = "user_uid")
    val userUid: UUID?,
    @MappedProperty(value = "first_name")
    val firstName: String?,
    @MappedProperty(value = "last_name")
    val lastName: String?,
    @MappedProperty(value = "email")
    val email: String?, // TODO remove ? after fix of CP-105
    @MappedProperty(value = "system_account")
    val systemAccount: Boolean? = false,
    @MappedProperty(value = "plan_code")
    val planCode: String? = null,
    @MappedProperty(value = "plan_name")
    val planName: String? = null,
    @MappedProperty(value = "plan_expiry_date")
    val planExpiryDate: OffsetDateTime? = null,
    @MappedProperty(value = "plan_status")
    val billingPlanStatus: BillingPlanStatus? = null,
    @MappedProperty(value = "access_status")
    val accessStatus: AccessStatus? = null,
    @MappedProperty(value = "can_perform_billable_operations")
    val canPerformBillableOperations: Boolean? = null,
    @MappedProperty(value = "balance_snapshot")
    val balanceSnapshot: BigDecimal? = null,
    @MappedProperty(value = "parent_account_uid")
    val parentAccountUid: UUID? = null,
    @MappedProperty(value = "parent_account_name")
    val parentAccountName: String? = null,
)

fun Page<AccountsWithOwnerPrj>.toPaginatedResponse(): PaginatedResponse<AccountWithOwnerDto> = EntityPaginatedResponse(
    this.content.map { it.toDto() },
    this.totalSize,
    this.pageNumber,
    this.size
)
