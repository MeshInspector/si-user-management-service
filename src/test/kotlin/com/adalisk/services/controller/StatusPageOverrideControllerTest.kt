package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.StatusPageOverrideDto
import com.adalisk.services.dto.StatusPageOverrideRequestDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.statuspage.InMemoryStatusPageOverrideStorage
import com.adalisk.services.statuspage.StatusPageCheckStatus
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import io.micronaut.core.type.Argument
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class StatusPageOverrideControllerTest {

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

    @Inject
    lateinit var accountHierarchyRepository: AccountHierarchyRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    @Inject
    lateinit var storage: InMemoryStatusPageOverrideStorage

    private val rootJwt get() = userGeneratorForSecurityPass.generateTestJwt()

    @BeforeEach
    fun setUp(): Unit = runBlocking {
        accountHierarchyRepository.deleteAll()
        userRoleRepository.deleteAll()
        groupRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        roleRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        val rootAccount = accountRepository.save(
            Account(
                uid = UUID.randomUUID(),
                accountName = "Root Admin Account",
                accountOwnerId = DEFAULT_ACCOUNT_OWNER_ID,
                appName = AppName.SMILEINSPECTOR,
            )
        )
        userGeneratorForSecurityPass.createUserWithAdminPermissions(rootAccount)
    }

    @AfterEach
    fun tearDown() = storage.clear()

    private fun put(checkId: String, request: StatusPageOverrideRequestDto, jwt: String = rootJwt): StatusPageOverrideDto =
        client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/status-page/overrides/$checkId", request).bearerAuth(jwt),
            StatusPageOverrideDto::class.java,
        )

    private fun list(): List<StatusPageOverrideDto> =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/status-page/overrides").bearerAuth(rootJwt),
            Argument.listOf(StatusPageOverrideDto::class.java),
        )

    private fun delete(path: String): HttpStatus =
        client.toBlocking().exchange(HttpRequest.DELETE<Any>(path).bearerAuth(rootJwt), Any::class.java).status

    private fun statusOf(request: MutableHttpRequest<*>): HttpStatus =
        assertThrows<HttpClientResponseException> { client.toBlocking().exchange(request, Any::class.java) }.status

    @Test
    fun rootAdminSetsAndListsOverrides() {
        put("portal", StatusPageOverrideRequestDto(StatusPageCheckStatus.OPERATIONAL))
        val saved = put("cases-api", StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE, " Storage outage "))

        assertEquals("Storage outage", saved.message)
        assertEquals("test.user@example.com", saved.updatedBy)
        assertEquals(listOf("cases-api", "portal"), list().map { it.checkId })
        assertEquals(StatusPageCheckStatus.OUT_OF_SERVICE, list().first().status)
    }

    @Test
    fun blankMessageIsStoredAsNoMessage() {
        put("cases-api", StatusPageOverrideRequestDto(StatusPageCheckStatus.PARTIALLY_AVAILABLE, "   "))

        assertNull(list().single().message)
    }

    @Test
    fun invalidCheckIdOrTooLongMessageIsRejected() {
        assertEquals(
            HttpStatus.BAD_REQUEST,
            statusOf(HttpRequest.PUT("/v1/status-page/overrides/Bad_Id", StatusPageOverrideRequestDto(StatusPageCheckStatus.OPERATIONAL)).bearerAuth(rootJwt)),
        )
        assertEquals(
            HttpStatus.BAD_REQUEST,
            statusOf(
                HttpRequest.PUT(
                    "/v1/status-page/overrides/cases-api",
                    StatusPageOverrideRequestDto(StatusPageCheckStatus.OPERATIONAL, "x".repeat(501)),
                ).bearerAuth(rootJwt)
            ),
        )
        assertEquals(
            HttpStatus.BAD_REQUEST,
            statusOf(HttpRequest.PUT("/v1/status-page/overrides/cases-api", mapOf("status" to "UNKNOWN")).bearerAuth(rootJwt)),
        )
        assertEquals(emptyList<StatusPageOverrideDto>(), list())
    }

    @Test
    fun deleteRemovesOneOverrideAndIgnoresMissingOnes() {
        put("cases-api", StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE))
        put("portal", StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE))

        assertEquals(HttpStatus.NO_CONTENT, delete("/v1/status-page/overrides/cases-api"))
        assertEquals(HttpStatus.NO_CONTENT, delete("/v1/status-page/overrides/cases-api"))
        assertEquals(listOf("portal"), list().map { it.checkId })
    }

    @Test
    fun deleteAllRemovesEveryOverride() {
        put("cases-api", StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE))
        put("portal", StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE))

        assertEquals(HttpStatus.NO_CONTENT, delete("/v1/status-page/overrides"))
        assertEquals(emptyList<StatusPageOverrideDto>(), list())
    }

    @Test
    fun nonRootUserIsRejected() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=${AppName.SMILEINSPECTOR}",
                UserDto(firstName = "Owner", lastName = "Owner", email = "owner@example.com", accountUid = null, username = "owner@example.com"),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )
        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid.toString())
        val requests = listOf(
            HttpRequest.GET<Any>("/v1/status-page/overrides"),
            HttpRequest.PUT("/v1/status-page/overrides/cases-api", StatusPageOverrideRequestDto(StatusPageCheckStatus.OPERATIONAL)),
            HttpRequest.DELETE<Any>("/v1/status-page/overrides"),
        )

        requests.forEach { request ->
            assertTrue(statusOf(request.bearerAuth(ownerJwt)) in setOf(HttpStatus.FORBIDDEN, HttpStatus.UNAUTHORIZED))
        }
        assertEquals(emptyList<StatusPageOverrideDto>(), list())
    }
}
