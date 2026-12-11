package com.adalisk.services.limits

const val UNLIMITED = -1

typealias LimitLayer = Map<AccountLimit, Int>

fun resolveLimits(layers: List<LimitLayer>): Map<AccountLimit, Int?> =
    AccountLimit.entries.associateWith { limit ->
        layers.firstNotNullOfOrNull { it[limit] }?.takeIf { it != UNLIMITED }
    }
