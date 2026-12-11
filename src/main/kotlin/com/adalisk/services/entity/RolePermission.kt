package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime

@Serdeable
@MappedEntity(value = "role_permissions", alias = "rp")
data class RolePermission(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    var roleId: Long? = null,

    var permissionId: Long? = null,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null
)
