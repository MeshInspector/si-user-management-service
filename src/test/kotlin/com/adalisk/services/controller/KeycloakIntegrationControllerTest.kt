package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.KeycloakUserLookupRequestDto
import com.adalisk.services.dto.KeycloakUserLookupResponseDto
import com.adalisk.services.dto.UserExistsRequestDto
import com.adalisk.services.dto.UserExistsResponseDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.User
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.UserRepository
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

private const val API_TOKEN = "Bearer test-api-token"
private const val LOOKUP_PATH = "/v1/keycloak/users/lookup-by-email"
private const val EXISTS_PATH = "/v1/keycloak/users/exists-by-email"

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class KeycloakIntegrationControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    private lateinit var account: Account

    @BeforeEach
    fun setUp() {
        runBlocking {
            account = accountRepository.save(
                Account(
                    uid = UUID.randomUUID(),
                    accountName = "Keycloak Lookup Account ${UUID.randomUUID()}",
                    accountOwnerId = null,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR,
                )
            )
        }
    }

    private fun saveUser(email: String, disabled: Boolean = false): User = runBlocking {
        userRepository.save(
            User(
                uid = UUID.randomUUID(),
                firstName = "Mig",
                lastName = "Rating",
                email = email,
                accountId = account.id,
                username = email,
                disabled = disabled,
            )
        )
    }

    private fun lookup(email: String, token: String = API_TOKEN) =
        client.toBlocking().retrieve(
            HttpRequest.POST(LOOKUP_PATH, KeycloakUserLookupRequestDto(email = email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", token),
            KeycloakUserLookupResponseDto::class.java,
        )

    private fun exists(email: String, token: String = API_TOKEN) =
        client.toBlocking().retrieve(
            HttpRequest.POST(EXISTS_PATH, UserExistsRequestDto(email = email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", token),
            UserExistsResponseDto::class.java,
        )

    @Test
    fun `exists-by-email reports a known address, guarded by the api token rather than a permission`() {
        val user = saveUser("known-${UUID.randomUUID()}@example.com")

        assertTrue(exists(user.email).exists)
        assertTrue(exists(user.email.uppercase()).exists) { "must match case-insensitively" }
    }

    @Test
    fun `exists-by-email reports an unknown address as absent rather than 404`() {
        assertFalse(exists("nobody-${UUID.randomUUID()}@example.com").exists) {
            "the registration form needs a boolean here, not an error"
        }
    }

    @Test
    fun `exists-by-email refuses a call without the api token`() {
        val exception = assertThrows<HttpClientResponseException> {
            exists("whoever@example.com", token = "Bearer wrong-token")
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun `returns the user the keycloak federation provider needs`() {
        val user = saveUser("migrating-${UUID.randomUUID()}@example.com")

        val response = lookup(user.email)

        assertNotNull(response)
        assertEquals(user.uid, response.uid) {
            "uid must be the value Keycloak adopts as its own user id; the whole migration rests on it"
        }
        assertEquals(user.email, response.email)
        assertEquals("Mig", response.firstName)
        assertEquals("Rating", response.lastName)
        assertFalse(response.disabled)
    }

    @Test
    fun `serialises exactly the field names the keycloak extension parses`() {
        val user = saveUser("shape-${UUID.randomUUID()}@example.com")

        val raw = client.toBlocking().retrieve(
            HttpRequest.POST(LOOKUP_PATH, KeycloakUserLookupRequestDto(email = user.email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Authorization", API_TOKEN),
            String::class.java,
        )

        listOf("uid", "email", "firstName", "lastName", "disabled").forEach { field ->
            assertTrue(raw.contains("\"$field\"")) {
                "the response must carry $field verbatim; LookupByEmailResponse in the keycloak " +
                    "extension parses these names. Got: $raw"
            }
        }
    }

    @Test
    fun `matches the email case-insensitively, like exists-by-email does`() {
        val user = saveUser("MixedCase-${UUID.randomUUID()}@Example.COM".lowercase())

        val response = lookup(user.email.uppercase())

        assertEquals(user.uid, response.uid)
    }

    @Test
    fun `reports a user disabled in ums as disabled`() {
        val user = saveUser("suspended-${UUID.randomUUID()}@example.com", disabled = true)

        val response = lookup(user.email)

        assertTrue(response.disabled) {
            "a user disabled in UMS must not be able to authenticate through Keycloak's side door"
        }
    }

    @Test
    fun `answers 404 for an unknown email, which the provider reads as no such user`() {
        val exception = assertThrows<HttpClientResponseException> {
            lookup("nobody-${UUID.randomUUID()}@example.com")
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
    }

    @Test
    fun `refuses a call without the api token`() {
        val user = saveUser("guarded-${UUID.randomUUID()}@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            lookup(user.email, token = "Bearer wrong-token")
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }
}
