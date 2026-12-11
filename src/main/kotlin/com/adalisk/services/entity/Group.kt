package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime
import java.util.UUID

@Serdeable
@MappedEntity(value = "groups", alias = "g")
data class Group(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val uid: UUID,

    val name: String,

    val accountId: Long,

    var disabled: Boolean = false,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    @field:TypeDef(type = DataType.TIMESTAMP)
    var updatedWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null
)
