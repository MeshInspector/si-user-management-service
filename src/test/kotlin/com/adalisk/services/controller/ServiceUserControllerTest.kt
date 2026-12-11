package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import io.micronaut.core.type.Argument
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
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
class ServiceUserControllerTest {

    companion object {
        private const val API_TOKEN = "test-api-token"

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
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            groupRepository.deleteAll()
            roleRepository.deleteAll()
            userRepository.deleteAllExceptDefaultUsers()
            accountBillingStateRepository.deleteAll()
            accountRepository.deleteAllExceptDefaultAccounts()

            val defaultUser = userRepository.findById(DEFAULT_ACCOUNT_OWNER_ID)
                ?: throw IllegalStateException("Default user not found")

            val account = accountRepository.save(
                Account(
                    uid = UUID.randomUUID(),
                    accountName = "Service User Setup Account",
                    accountOwnerId = defaultUser.id,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)
        }
    }

    @Test
    fun testReturnsTheServiceUserWithItsPermissions() {
        val owner = registerAccountOwner("service.user.lookup@example.com", "serviceuserlookup")
        val integration = createApiIntegration(owner)

        val response = fetchServiceUser(owner.accountUid!!, API_TOKEN)

        assertEquals(HttpStatus.OK, response.status)
        val body = response.body()!!
        assertEquals(integration["userUid"], body["userUid"])
        assertEquals(owner.accountUid.toString(), body["accountUid"])

        @Suppress("UNCHECKED_CAST")
        val permissions = body["permissions"] as List<Map<String, Any>>
        assertTrue(permissions.isNotEmpty(), "Service user must expose its effective permissions")
        assertTrue(
            permissions.all { it["permissionCode"] != null && it["permissionUid"] != null },
            "Each permission must carry both code and uid, was $permissions"
        )

        runBlocking {
            val roleUid = UUID.fromString(integration["roleUid"] as String)
            val rolePermissions = roleRepository.findPermissionsByRoleUid(roleUid)
            val billable = rolePermissions.filter { it.billable }.map { it.code }.toSet()
            val nonBillable = rolePermissions.filterNot { it.billable }.map { it.code }.toSet()
            val returned = permissions.map { it["permissionCode"] }.toSet()

            assertTrue(billable.isNotEmpty(), "The Service User role is expected to carry billable permissions")
            assertEquals(
                nonBillable,
                returned,
                "A fresh account cannot perform billable operations, so the service user must get only the non-billable permissions"
            )
        }
    }

    @Test
    fun testReturnsNotFoundWhenAccountHasNoIntegration() {
        val owner = registerAccountOwner("service.user.none@example.com", "serviceusernone")

        val exception = assertThrows<HttpClientResponseException> {
            fetchServiceUser(owner.accountUid!!, API_TOKEN)
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
    }

    @Test
    fun testRejectsCallWithoutTheApiToken() {
        val owner = registerAccountOwner("service.user.noauth@example.com", "serviceusernoauth")
        createApiIntegration(owner)

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.GET<Any>("/v1/service-users/by-account/${owner.accountUid}"),
                Argument.mapOf(String::class.java, Any::class.java)
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
        assertEquals(
            HttpStatus.OK,
            fetchServiceUser(owner.accountUid!!, API_TOKEN).status,
            "The same route must answer with the api token, otherwise the rejection proves nothing"
        )
    }

    @Test
    fun testRejectsCallWithAWrongApiToken() {
        val owner = registerAccountOwner("service.user.badauth@example.com", "serviceuserbadauth")
        createApiIntegration(owner)

        val exception = assertThrows<HttpClientResponseException> {
            fetchServiceUser(owner.accountUid!!, "not-the-api-token")
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
        assertEquals(
            HttpStatus.OK,
            fetchServiceUser(owner.accountUid!!, API_TOKEN).status,
            "The same route must answer with the api token, otherwise the rejection proves nothing"
        )
    }

    @Test
    fun testDoesNotLeakTheServiceUserOfAnotherAccount() {
        val first = registerAccountOwner("service.user.first@example.com", "serviceuserfirst")
        val second = registerAccountOwner("service.user.second@example.com", "serviceusersecond")
        val firstIntegration = createApiIntegration(first)

        val exception = assertThrows<HttpClientResponseException> {
            fetchServiceUser(second.accountUid!!, API_TOKEN)
        }
        assertEquals(HttpStatus.NOT_FOUND, exception.status)

        val stillThere = fetchServiceUser(first.accountUid!!, API_TOKEN).body()!!
        assertEquals(firstIntegration["userUid"], stillThere["userUid"])
    }

    private fun registerAccountOwner(email: String, username: String): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Account",
                    lastName = "Owner",
                    email = email,
                    accountUid = null,
                    username = username
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

    private fun createApiIntegration(owner: UserDto): Map<String, Any> =
        client.toBlocking().exchange(
            HttpRequest.POST("/v1/accounts/current/api-integrations", mapOf("name" to "Integration"))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())),
            Argument.mapOf(String::class.java, Any::class.java)
        ).body()!!

    private fun fetchServiceUser(accountUid: UUID, apiToken: String) =
        client.toBlocking().exchange(
            HttpRequest.GET<Any>("/v1/service-users/by-account/$accountUid").bearerAuth(apiToken),
            Argument.mapOf(String::class.java, Any::class.java)
        )
}
