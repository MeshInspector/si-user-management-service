package com.adalisk.services.dto

enum class AccountRegion {
    US,
    EUROPE,
    OTHER;

    companion object {
        fun fromWire(value: String?): AccountRegion? {
            if (value == null) return null
            return entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
                ?: throw IllegalArgumentException("Unknown account region: $value. Allowed: ${entries.joinToString()}")
        }
    }
}
