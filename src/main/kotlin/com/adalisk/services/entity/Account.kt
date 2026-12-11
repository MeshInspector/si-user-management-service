package com.adalisk.services.entity

import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AppName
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
@MappedEntity(value = "accounts", alias = "a")
data class Account(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val uid: UUID,

    @field:MappedProperty(value = "account_name")
    val accountName: String,

    @field:MappedProperty(value = "app_name")
    var appName: AppName,

    var region: AccountRegion = AccountRegion.OTHER,

    @field:MappedProperty(value = "account_owner_id")
    var accountOwnerId: Long? = null,

    var disabled: Boolean = false,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    @field:TypeDef(type = DataType.TIMESTAMP)
    val updatedWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null,

    @field:MappedProperty(value = "system_account")
    val systemAccount: Boolean = false
)
