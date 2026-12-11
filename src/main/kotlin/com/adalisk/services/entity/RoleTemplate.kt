package com.adalisk.services.entity

import com.adalisk.services.dto.AppName
import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.data.annotation.TypeDef
import io.micronaut.data.model.DataType
import io.micronaut.serde.annotation.Serdeable
import java.time.OffsetDateTime
import java.util.UUID

@Serdeable
@MappedEntity(value = "role_templates", alias = "rt")
data class RoleTemplate(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    val uid: UUID,

    var roleName: String,

    var roleDescription: String? = null,

    var autoAssignToUsers: Boolean = false,

    var autoAssignToGroups: Boolean = false,

    var autoUpgradePermissionList: Boolean = false,

    // should not be set on the UI. Only via flyway migrations
    var systemRole: Boolean = false,

    var defaultRole: Boolean = false,

    var disabled: Boolean = false,

    var priority: Int = 0,

    val clientEditable: Boolean = true,

    var appName: AppName? = null,

    var planCode: String? = null,

    @field:TypeDef(type = DataType.TIMESTAMP)
    val createdWhen: OffsetDateTime = OffsetDateTime.now(),

    var createdBy: Long? = null,
)
