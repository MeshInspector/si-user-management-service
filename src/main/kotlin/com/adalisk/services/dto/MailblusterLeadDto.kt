package com.adalisk.services.dto

import io.micronaut.serde.annotation.Serdeable

@Serdeable
data class MailblusterLeadDto(
    val email: String,
    val firstName: String = "",
    val lastName: String = "",
    val subscribed: Boolean = true,
    val overrideExisting: Boolean = false,
)
