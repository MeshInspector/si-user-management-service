package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
open class PaginatedResponse<T>(
    override val items: List<T>,
    val totalCount: Long,
    val page: Int,
    val pageSize: Int
) : ListResponse<T>(items)

@Serdeable
class EntityPaginatedResponse<T>(
    items: List<T> = emptyList(),
    totalCount: Long = 0L,
    page: Int = 0,
    pageSize: Int = 0
) : PaginatedResponse<T>(
    items = items,
    totalCount = totalCount,
    page = page,
    pageSize = pageSize
)