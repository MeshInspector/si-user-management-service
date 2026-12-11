package com.adalisk.services.service

import com.adalisk.services.client.MailblusterClient
import com.adalisk.services.config.MailblusterConfiguration
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.MailblusterLeadDto
import com.adalisk.services.dto.UserDto
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory

@Singleton
open class MailingListService(
    private val mailblusterClient: MailblusterClient,
    private val mailblusterConfiguration: MailblusterConfiguration,
    private val backgroundTaskManager: BackgroundTaskManager,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open fun subscribeInBackground(user: UserDto, appName: AppName) {
        backgroundTaskManager.runBackground {
            runCatching { subscribe(user, appName) }.onFailure {
                log.error("Failed to subscribe ${user.email} to the $appName mailing list", it)
            }
        }
    }

    open fun syncInBackground(user: UserDto, appName: AppName) {
        backgroundTaskManager.runBackground {
            runCatching { sync(user, appName) }.onFailure {
                log.error("Failed to sync ${user.email} with the $appName mailing list", it)
            }
        }
    }

    open suspend fun sync(user: UserDto, appName: AppName) {
        if (user.marketingEmailsOptIn) {
            subscribe(user, appName)
        } else {
            unsubscribe(user, appName)
        }
    }

    // TODO: call Mailbluster once the unsubscribe endpoint is confirmed
    open suspend fun unsubscribe(user: UserDto, appName: AppName) {
        log.warn("Unsubscribe is not implemented, ${user.email} stays on the $appName mailing list")
    }

    open suspend fun subscribe(user: UserDto, appName: AppName) {
        if (!mailblusterConfiguration.enabled) {
            log.debug("Mailbluster integration is disabled, skipping subscription of ${user.email}")
            return
        }

        if (!user.marketingEmailsOptIn) {
            log.info("User ${user.email} is not subscribed to mailings, skipping Mailbluster call")
            return
        }

        val apiKey = mailblusterConfiguration.apiKeyFor(appName)
        if (apiKey == null) {
            log.error(
                "Cannot subscribe ${user.email} to the $appName mailing list: " +
                    "no Mailbluster API key is configured for app name $appName"
            )
            return
        }

        val lead = MailblusterLeadDto(
            email = user.email,
            firstName = user.firstName,
            lastName = user.lastName,
            subscribed = true,
            overrideExisting = false,
        )

        runCatching { mailblusterClient.createLead(apiKey, lead) }
            .onSuccess { log.info("Added user ${user.email} to the $appName mailing list") }
            .onFailure { log.error("Failed to add user ${user.email} to the $appName mailing list", it) }
    }
}
