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
@MappedEntity(value = "roles", alias = "r")
data class Role(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val uid: UUID,

    var name: String,

    var disabled: Boolean = false,

    val accountId: Long,

    var description: String? = null,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    @field:TypeDef(type = DataType.TIMESTAMP)
    var updatedWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null,

    val systemRole: Boolean = false,

    var autoAssignToUsers: Boolean = false,

    var autoAssignToGroups: Boolean = false,

    var autoUpgradePermissionList: Boolean = false,

    var roleTemplateId: Long? = null,

    var priority: Int = 0,

    val clientEditable: Boolean = true,
)
