package com.adalisk.services.dto

import io.micronaut.core.annotation.Introspected
import io.micronaut.serde.annotation.Serdeable

@Serdeable
@Introspected
open class ListResponse<T>(
    open val items: List<T> = emptyList()
)

/* Needed for tests mostly to properly parse the response */
@Serdeable
@Introspected
open class UsersListResponse(
    items: List<UserSummaryDto> = emptyList(),
) : ListResponse<UserSummaryDto>(items)

/* Needed for tests mostly to properly parse the response */
@Serdeable
@Introspected
open class AccountsWithOwnerListResponse(
    items: List<AccountWithOwnerDto> = emptyList(),
) : ListResponse<AccountWithOwnerDto>(items)

@Serdeable
@Introspected
open class GroupsListResponse(
    items: List<GroupDto> = emptyList(),
) : ListResponse<GroupDto>(items)
