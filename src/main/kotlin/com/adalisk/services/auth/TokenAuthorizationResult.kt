package com.adalisk.services.auth

import com.adalisk.services.dto.UserEffectivePermissionsDto
import java.util.UUID

data class TokenAuthorizationResult(
    val username: String,
    val userUid: UUID?,
    val userEmail: String?,
    val accountUid: UUID?,
    val accountName: String?,
    val disabled: Boolean = false,
    val permissions: List<String>,
    val isPublicAccess: Boolean = false,
    val publicToken: String? = null,
    val regionRestrictedAccess: Boolean = false,
)

fun UserEffectivePermissionsDto.toTokenAuthorizationResult(
    isPublicAccess: Boolean = false,
    publicToken: String? = null,
) = TokenAuthorizationResult(
    username = username,
    userUid = userUid,
    userEmail = userEmail,
    accountUid = accountUid,
    accountName = accountName,
    disabled = disabled,
    permissions = permissions.mapNotNull { it.permissionCode },
    isPublicAccess = isPublicAccess,
    publicToken = publicToken,
    regionRestrictedAccess = regionRestrictedAccess,
)