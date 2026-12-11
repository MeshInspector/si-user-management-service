package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.MappedProperty
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime
import java.util.UUID

@Serdeable
@MappedEntity(value = "users", alias = "u")
data class User(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val uid: UUID,

    var firstName: String,

    var lastName: String,

    var email: String,

    var accountId: Long,

    var username: String = "",

    var disabled: Boolean = false,

    @field:MappedProperty(value = "is_consent_accepted")
    var isConsentAccepted: Boolean = false,

    @field:MappedProperty(value = "marketing_emails_opt_in")
    var marketingEmailsOptIn: Boolean = false,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    @field:TypeDef(type = DataType.TIMESTAMP)
    var updatedWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null,

    val systemUser: Boolean = false,

    val serviceUser: Boolean = false,

    @field:MappedProperty(value = "region_restricted_access")
    var regionRestrictedAccess: Boolean = false
)
