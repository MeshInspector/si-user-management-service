package com.adalisk.services.exceptions

import com.adalisk.services.limits.AccountLimit

class LimitExceededException(
    val limit: AccountLimit,
    val max: Int,
    val current: Long,
) : RuntimeException("Limit ${limit.key} of $max reached")
