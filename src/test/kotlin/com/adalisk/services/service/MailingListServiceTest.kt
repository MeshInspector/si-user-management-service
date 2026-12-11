package com.adalisk.services.service

import com.adalisk.services.client.MailblusterClient
import com.adalisk.services.config.MailblusterConfiguration
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserDto
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.wheneverBlocking

class MailingListServiceTest {

    private fun serviceFor(
        client: MailblusterClient,
        apiKeys: Map<String, String>,
    ) = MailingListService(
        mailblusterClient = client,
        mailblusterConfiguration = MailblusterConfiguration().apply { this.apiKeys = apiKeys },
        backgroundTaskManager = BackgroundTaskManager(),
    )

    private fun user() = UserDto(
        firstName = "Test",
        lastName = "User",
        email = "test.user@example.com",
        username = "testuser",
        marketingEmailsOptIn = true,
    )

    @Test
    fun testMissingApiKeyDoesNotThrowAndDoesNotCallMailbluster() {
        val client = mock<MailblusterClient>()
        val service = serviceFor(client, emptyMap())

        assertDoesNotThrow {
            runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }
        }
        verifyBlocking(client, never()) { createLead(any(), any()) }
    }

    @Test
    fun testBlankApiKeyDoesNotThrowAndDoesNotCallMailbluster() {
        val client = mock<MailblusterClient>()
        val service = serviceFor(client, mapOf("smileinspector" to "  "))

        assertDoesNotThrow {
            runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }
        }
        verifyBlocking(client, never()) { createLead(any(), any()) }
    }

    @Test
    fun testApiKeyOfAnotherAppIsNotUsed() {
        val client = mock<MailblusterClient>()
        val service = serviceFor(client, mapOf("meshinspector" to "mi-key"))

        assertDoesNotThrow {
            runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }
        }
        verifyBlocking(client, never()) { createLead(any(), any()) }
    }

    @Test
    fun testOptedOutUserIsNotSentToMailbluster() {
        val client = mock<MailblusterClient>()
        val service = serviceFor(client, mapOf("smileinspector" to "si-key"))

        runBlocking {
            service.subscribe(user().copy(marketingEmailsOptIn = false), AppName.SMILEINSPECTOR)
        }
        verifyBlocking(client, never()) { createLead(any(), any()) }
    }

    @Test
    fun testConfiguredApiKeyIsUsedForItsApp() {
        val client = mock<MailblusterClient>()
        wheneverBlocking { client.createLead(any(), any()) }.thenReturn("{}")
        val service = serviceFor(client, mapOf("meshinspector" to "mi-key", "smileinspector" to "si-key"))

        runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }

        verifyBlocking(client) { createLead(eq("si-key"), any()) }
    }

    @Test
    fun testMailblusterFailureDoesNotThrow() {
        val client = mock<MailblusterClient>()
        wheneverBlocking { client.createLead(any(), any()) }
            .thenThrow(RuntimeException("mailbluster is down"))
        val service = serviceFor(client, mapOf("smileinspector" to "si-key"))

        assertDoesNotThrow {
            runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }
        }
    }

    @Test
    fun testSyncSubscribesAnOptedInUser() {
        val client = mock<MailblusterClient>()
        wheneverBlocking { client.createLead(any(), any()) }.thenReturn("{}")
        val service = serviceFor(client, mapOf("smileinspector" to "si-key"))

        runBlocking { service.sync(user(), AppName.SMILEINSPECTOR) }

        verifyBlocking(client) { createLead(eq("si-key"), any()) }
    }

    @Test
    fun testSyncOfAnOptedOutUserDoesNotCallMailbluster() {
        val client = mock<MailblusterClient>()
        val service = serviceFor(client, mapOf("smileinspector" to "si-key"))

        assertDoesNotThrow {
            runBlocking {
                service.sync(user().copy(marketingEmailsOptIn = false), AppName.SMILEINSPECTOR)
            }
        }
        verifyBlocking(client, never()) { createLead(any(), any()) }
    }

    @Test
    fun testIntegrationDisabledDoesNotCallMailbluster() {
        val client = mock<MailblusterClient>()
        val service = MailingListService(
            mailblusterClient = client,
            mailblusterConfiguration = MailblusterConfiguration().apply {
                enabled = false
                apiKeys = mapOf("smileinspector" to "si-key")
            },
            backgroundTaskManager = BackgroundTaskManager(),
        )

        runBlocking { service.subscribe(user(), AppName.SMILEINSPECTOR) }

        verifyBlocking(client, never()) { createLead(any(), any()) }
    }
}
