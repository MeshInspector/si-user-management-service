package com.adalisk.services.dto

data class CurrentUserPermissionsDto(
    val uid: String,
    val accountUid: String,
    val accountName: String,
    val disabled: Boolean = false,
    val permissions: List<String> = emptyList()
)