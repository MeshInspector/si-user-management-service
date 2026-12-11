package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime

@Serdeable
@MappedEntity(value = "group_roles", alias = "gr")
data class GroupRole(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    var groupId: Long? = null,

    var roleId: Long? = null,

    var createdBy: Long? = null
)
