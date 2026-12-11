package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime

@Serdeable
@MappedEntity(value = "account_hierarchy", alias = "ah")
data class AccountHierarchy(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val parentAccountId: Long,

    val childAccountId: Long,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    val createdBy: Long,
)
