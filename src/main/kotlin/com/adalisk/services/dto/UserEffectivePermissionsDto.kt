package com.adalisk.services.dto

import com.fasterxml.jackson.annotation.JsonInclude
import io.micronaut.serde.annotation.Serdeable
import java.util.UUID

const val RESTRICTION_CASE_CODE = "caseCode"
const val RESTRICTION_FILE_PATHS = "filePaths"

@Serdeable
data class UserEffectivePermissionsDto(
    val userUid: UUID,
    val userEmail: String,
    val firstName: String = "", // default for backward-compatible DynamoDB deserialization of pre-existing cache entries
    val lastName: String = "", // default for backward-compatible DynamoDB deserialization of pre-existing cache entries
    val disabled: Boolean,
    val username: String = "",
    val accountUid: UUID,
    val accountName: String,
    val lastPaymentStatus: String? = null,
    val permissions: List<UserPermissionsDto> = emptyList(), // DynamoDB skips empty lists while deserializing
    val billingState: AccountBillingStateDto? = null, // nullable for backward-compatible DynamoDB deserialization
    val topRole: RoleSummaryDto? = null, // nullable for backward-compatible DynamoDB deserialization and Public Access Tokens
    val parentAccountUid: UUID? = null,
    val parentAccountName: String? = null,
    @field:JsonInclude(JsonInclude.Include.NON_EMPTY)
    val additionalRestrictions: Map<String, Any>? = null,
    val accountRegion: String? = null,
    val regionRestrictedAccess: Boolean = false,
)
