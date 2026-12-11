package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.util.UUID

@Serdeable
data class GroupDto(
    @field:NotBlank(message = "Name cannot be blank")
    val name: String,
    @field:NotNull(message = "Account ID cannot be null")
    val accountUid: UUID,
    val disabled: Boolean = false,
    val uid: UUID? = null
)

@Serdeable
data class GroupStatusUpdateDto(
    val enabled: Boolean
)

@Serdeable
data class GroupsWithRolesListDto(val groups: List<GroupRolesDto> = emptyList()) {
    @Serdeable
    data class GroupRolesDto(
        val uid: String,
        val name: String,
        val accountUid: UUID,
        val accountName: String,
        val disabled: Boolean = false,
        val roles: List<String> = emptyList()
    )
}