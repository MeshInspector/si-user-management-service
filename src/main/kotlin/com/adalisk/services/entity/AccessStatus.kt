package com.adalisk.services.entity

enum class AccessStatus {
    /** Full access to the product. */
    ACTIVE,

    /** Access revoked. Plan has ended, was cancelled, or payment issues were not resolved. */
    INACTIVE,
}
