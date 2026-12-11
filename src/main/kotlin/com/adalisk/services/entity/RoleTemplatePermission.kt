package com.adalisk.services.entity

import io.micronaut.data.annotation.GeneratedValue
import io.micronaut.data.annotation.Id
import io.micronaut.data.annotation.MappedEntity
import io.micronaut.serde.annotation.Serdeable

@Serdeable
@MappedEntity(value = "role_template_permissions", alias = "rtp")
data class RoleTemplatePermission(
    @field:Id
    @field:GeneratedValue
    val id: Long = 0,

    var roleTemplateId: Long,

    var permissionId: Long

)
