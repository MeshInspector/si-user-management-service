package com.adalisk.services.entity

enum class BillingPlanStatus {
    /** Internal free mode used before real billing is set up. Not customer-facing. */
    BETA,

    /** Time-limited free trial. Full or partial access, no payment yet. */
    TRIAL,

    /** Paid and in good standing. Normal access. */
    ACTIVE,

    /** Payment failed but the plan has not been cut off yet. Grace period is in effect. */
    PAST_DUE,

    /** Plan is not active (e.g. paused, suspended, or otherwise disabled) but not cancelled or expired. */
    INACTIVE,

    /** Customer cancelled, but the plan may still be active until the end of the billing period. */
    CANCELLED,

    /** Billing period ended and the plan was not renewed or extended. */
    EXPIRED,
}
