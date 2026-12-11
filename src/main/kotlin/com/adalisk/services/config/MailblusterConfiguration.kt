package com.adalisk.services.config

import com.adalisk.services.dto.AppName
import io.micronaut.context.annotation.ConfigurationProperties

@ConfigurationProperties("mailbluster")
class MailblusterConfiguration {
    var enabled: Boolean = true
    var apiKeys: Map<String, String> = emptyMap()

    fun apiKeyFor(appName: AppName): String? = apiKeys.entries
        .firstOrNull { it.key.equals(appName.name, ignoreCase = true) }
        ?.value
        ?.takeIf { it.isNotBlank() }
}
