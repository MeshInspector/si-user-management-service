package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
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
import com.adalisk.services.service.CognitoIdentityProviderWrapper
import com.adalisk.services.service.KeycloakAdminWrapper
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import io.micronaut.core.type.Argument
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.annotation.MockBean
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.clearInvocations
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verifyBlocking
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class ApiIntegrationControllerTest {

    companion object {
        private const val SERVICE_USER_ROLE_NAME = "Service User"

        lateinit var cognitoMock: CognitoIdentityProviderWrapper

        lateinit var keycloakMock: KeycloakAdminWrapper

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

    @Inject
    lateinit var cognitoBean: CognitoIdentityProviderWrapper

    @Inject
    lateinit var keycloakBean: KeycloakAdminWrapper

    @MockBean(CognitoIdentityProviderWrapper::class)
    fun cognitoIdentityProviderWrapper(): CognitoIdentityProviderWrapper = mock<CognitoIdentityProviderWrapper> {
        onBlocking { deleteUser(any()) } doReturn Unit
        onBlocking { disableUser(any()) } doReturn Unit
        onBlocking { enableUser(any()) } doReturn Unit
    }.also { cognitoMock = it }

    @MockBean(KeycloakAdminWrapper::class)
    fun keycloakAdminWrapper(): KeycloakAdminWrapper = mock<KeycloakAdminWrapper> {
        onBlocking { deleteUser(any()) } doReturn Unit
    }.also { keycloakMock = it }

    @BeforeEach
    fun resetIdentityProviderMocks() {
        runBlocking {
            cognitoBean.deleteUser("warm-up")
            keycloakBean.deleteUser(UUID.randomUUID())
        }
        clearInvocations(cognitoMock, keycloakMock)
    }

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
                    accountName = "Api Integration Setup Account",
                    accountOwnerId = defaultUser.id,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)
        }
    }

    @Test
    fun testCreateApiIntegrationCreatesServiceUserWithRoleFromTemplate() {
        val owner = registerAccountOwner("api.integration.owner@example.com", "apiintegrationowner")

        val response = createApiIntegration(jwtFor(owner), mapOf("name" to "Zapier"))

        assertEquals(HttpStatus.CREATED, response.status)
        val body = response.body()!!
        val serviceUserUid = UUID.fromString(body["userUid"] as String)
        assertEquals(owner.accountUid.toString(), body["accountUid"])
        assertEquals(SERVICE_USER_ROLE_NAME, body["roleName"])

        runBlocking {
            val serviceUser = userRepository.findByUid(serviceUserUid)
            assertNotNull(serviceUser)
            assertTrue(serviceUser!!.serviceUser, "Created user must be flagged as a service user")
            assertFalse(serviceUser.systemUser, "Service user must not be a system user")

            val account = accountRepository.findByUid(owner.accountUid!!)!!
            assertEquals(account.id, serviceUser.accountId, "Service user must live in the caller's account")

            val roles = roleRepository.findRolesByUserUid(serviceUserUid)
            assertEquals(1, roles.size, "Service user must have exactly the Service User role")
            assertEquals(SERVICE_USER_ROLE_NAME, roles.single().name)
            assertEquals(UUID.fromString(body["roleUid"] as String), roles.single().uid)

            val template = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)!!
            assertEquals(template.id, roles.single().roleTemplateId)
        }
    }

    @Test
    fun testCreateApiIntegrationWithoutNameFallsBackToTheDefaultName() {
        val owner = registerAccountOwner("api.integration.noname@example.com", "apiintegrationnoname")

        val body = createApiIntegration(jwtFor(owner), emptyMap()).body()!!

        assertEquals("API Integration", body["name"])
        assertTrue(
            (body["email"] as String).endsWith("@service.local"),
            "Service user email must use the synthetic service domain, was ${body["email"]}"
        )
    }

    @Test
    fun testCreatedServiceUserRoleHasTheSamePermissionsAsTheTemplate() {
        val owner = registerAccountOwner("api.integration.perms@example.com", "apiintegrationperms")

        val body = createApiIntegration(jwtFor(owner), mapOf("name" to "Perms")).body()!!

        runBlocking {
            val template = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)!!
            val templatePermissionCodes = roleTemplateRepository
                .findPermissionsByRoleTemplateId(template.id)
                .map { it.code }
                .toSet()
            val rolePermissionCodes = roleRepository
                .findPermissionsByRoleUid(UUID.fromString(body["roleUid"] as String))
                .map { it.code }
                .toSet()

            assertTrue(templatePermissionCodes.isNotEmpty(), "Service User template must have permissions")
            assertEquals(templatePermissionCodes, rolePermissionCodes)
        }
    }

    @Test
    fun testServiceUserTemplateHasTheSamePermissionsAsTechnician() {
        runBlocking {
            val serviceUserTemplate = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)
            assertNotNull(serviceUserTemplate, "Service User role template must be seeded by a migration")
            val technicianTemplate = roleTemplateRepository.findByRoleName(RoleName.TECHNICIAN)!!

            assertFalse(serviceUserTemplate!!.defaultRole, "Service User must not be a default role")
            assertTrue(serviceUserTemplate.autoUpgradePermissionList)
            assertFalse(serviceUserTemplate.autoAssignToUsers)
            assertFalse(serviceUserTemplate.autoAssignToGroups)

            val serviceUserPermissions = roleTemplateRepository
                .findPermissionsByRoleTemplateId(serviceUserTemplate.id).map { it.code }.toSet()
            val technicianPermissions = roleTemplateRepository
                .findPermissionsByRoleTemplateId(technicianTemplate.id).map { it.code }.toSet()

            assertEquals(technicianPermissions, serviceUserPermissions)
        }
    }

    @Test
    fun testServiceUserRoleIsNotCreatedWhenAccountIsCreated() {
        val owner = registerAccountOwner("api.integration.fresh@example.com", "apiintegrationfresh")

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            val template = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)!!
            val serviceUserRoles = roleRepository.findByRoleTemplateId(template.id)
                .filter { it.accountId == account.id }

            assertTrue(
                serviceUserRoles.isEmpty(),
                "Service User role must only appear after createApiIntegration is called"
            )
        }
    }

    @Test
    fun testCreateApiIntegrationIsIdempotentForTheAccount() {
        val owner = registerAccountOwner("api.integration.repeat@example.com", "apiintegrationrepeat")
        val ownerJwt = jwtFor(owner)

        val first = createApiIntegration(ownerJwt, mapOf("name" to "First"))
        val second = createApiIntegration(ownerJwt, mapOf("name" to "Second"))

        assertEquals(HttpStatus.CREATED, first.status)
        assertEquals(HttpStatus.OK, second.status)
        assertEquals(first.body()!!["userUid"], second.body()!!["userUid"])
        assertEquals(first.body()!!["roleUid"], second.body()!!["roleUid"])

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            val serviceUsers = userRepository.findByAccountId(account.id).filter { it.serviceUser }
            assertEquals(1, serviceUsers.size, "A second call must not create another service user")

            val template = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)!!
            val serviceUserRoles = roleRepository.findByRoleTemplateId(template.id)
                .filter { it.accountId == account.id }
            assertEquals(1, serviceUserRoles.size, "A second call must not create another Service User role")
        }
    }

    @Test
    fun testCreateApiIntegrationIsRejectedForUserWithoutAccountAdmin() {
        val owner = registerAccountOwner("api.integration.denied.owner@example.com", "apiintegrationdeniedowner")
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Regular",
                    lastName = "User",
                    email = "api.integration.denied.regular@example.com",
                    accountUid = owner.accountUid,
                    username = "apiintegrationdeniedregular"
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            createApiIntegration(jwtFor(regularUser), mapOf("name" to "Denied"))
        }

        assertTrue(
            exception.status == HttpStatus.FORBIDDEN || exception.status == HttpStatus.UNAUTHORIZED,
            "Expected FORBIDDEN or UNAUTHORIZED but was ${exception.status}"
        )

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            assertTrue(userRepository.findByAccountId(account.id).none { it.serviceUser })
        }

        assertEquals(
            HttpStatus.CREATED,
            createApiIntegration(jwtFor(owner), mapOf("name" to "Allowed")).status,
            "The same route must succeed for the account owner, otherwise the rejection above proves nothing"
        )
    }

    @Test
    fun testDeleteApiIntegrationRemovesTheServiceUserWithoutTouchingIdentityProviders() {
        val owner = registerAccountOwner("api.integration.delete@example.com", "apiintegrationdelete")
        val ownerJwt = jwtFor(owner)
        val created = createApiIntegration(ownerJwt, mapOf("name" to "Doomed")).body()!!
        val serviceUserUid = UUID.fromString(created["userUid"] as String)

        val response = deleteApiIntegration(ownerJwt)

        assertEquals(HttpStatus.NO_CONTENT, response.status)
        runBlocking {
            assertNull(userRepository.findByUid(serviceUserUid), "Service user must be gone from the database")
        }
        verifyBlocking(cognitoMock, never()) { deleteUser(any()) }
        verifyBlocking(keycloakMock, never()) { deleteUser(any()) }
    }

    @Test
    fun testDeleteApiIntegrationKeepsTheServiceUserRoleForReuse() {
        val owner = registerAccountOwner("api.integration.rolekept@example.com", "apiintegrationrolekept")
        val ownerJwt = jwtFor(owner)
        val created = createApiIntegration(ownerJwt, mapOf("name" to "First")).body()!!

        deleteApiIntegration(ownerJwt)
        val recreated = createApiIntegration(ownerJwt, mapOf("name" to "Second"))

        assertEquals(HttpStatus.CREATED, recreated.status)
        assertNotEquals(created["userUid"], recreated.body()!!["userUid"], "A new service user must be created")
        assertEquals(created["roleUid"], recreated.body()!!["roleUid"], "The account role must be reused")

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            val template = roleTemplateRepository.findByRoleName(SERVICE_USER_ROLE_NAME)!!
            assertEquals(1, roleRepository.findByRoleTemplateId(template.id).count { it.accountId == account.id })
        }
    }

    @Test
    fun testDeleteApiIntegrationReturnsNotFoundWhenThereIsNoIntegration() {
        val owner = registerAccountOwner("api.integration.missing@example.com", "apiintegrationmissing")

        val exception = assertThrows<HttpClientResponseException> { deleteApiIntegration(jwtFor(owner)) }

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
    }

    @Test
    fun testDeletingServiceUserThroughTheUsersApiSkipsIdentityProviders() {
        val owner = registerAccountOwner("api.integration.userapi@example.com", "apiintegrationuserapi")
        val created = createApiIntegration(jwtFor(owner), mapOf("name" to "Via Users API")).body()!!
        val serviceUserUid = UUID.fromString(created["userUid"] as String)

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/$serviceUserUid")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        runBlocking {
            assertNull(userRepository.findByUid(serviceUserUid))
        }
        verifyBlocking(cognitoMock, never()) { deleteUser(any()) }
        verifyBlocking(keycloakMock, never()) { deleteUser(any()) }
    }

    @Test
    fun testDeletingRegularUserThroughTheUsersApiStillCallsIdentityProviders() {
        val owner = registerAccountOwner("api.integration.regulardelete@example.com", "apiintegrationregulardelete")
        val regular = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Regular",
                    lastName = "User",
                    email = "api.integration.regulardeleted@example.com",
                    accountUid = owner.accountUid,
                    username = "apiintegrationregulardeleted"
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/${regular.uid}")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        verifyBlocking(cognitoMock) { deleteUser(regular.username) }
        verifyBlocking(keycloakMock) { deleteUser(regular.uid!!) }
    }

    @Test
    fun testDeleteApiIntegrationIsRejectedForUserWithoutAccountAdmin() {
        val owner = registerAccountOwner("api.integration.deldenied@example.com", "apiintegrationdeldenied")
        createApiIntegration(jwtFor(owner), mapOf("name" to "Protected"))
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Regular",
                    lastName = "User",
                    email = "api.integration.deldenied.regular@example.com",
                    accountUid = owner.accountUid,
                    username = "apiintegrationdeldeniedregular"
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> { deleteApiIntegration(jwtFor(regularUser)) }

        assertTrue(
            exception.status == HttpStatus.FORBIDDEN || exception.status == HttpStatus.UNAUTHORIZED,
            "Expected FORBIDDEN or UNAUTHORIZED but was ${exception.status}"
        )

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            assertEquals(1, userRepository.findByAccountId(account.id).count { it.serviceUser })
        }
    }

    @Test
    fun testRootAdminCreatesApiIntegrationForAnotherAccount() {
        val owner = registerAccountOwner("api.integration.crossaccount@example.com", "apiintegrationcross")

        val response = createApiIntegrationForAccount(
            userGeneratorForSecurityPass.generateTestJwt(),
            owner.accountUid!!,
            mapOf("name" to "Zapier"),
        )

        assertEquals(HttpStatus.CREATED, response.status)
        val body = response.body()!!
        assertEquals(owner.accountUid.toString(), body["accountUid"])

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            val serviceUser = userRepository.findByAccountIdAndServiceUser(account.id, true)
            assertNotNull(serviceUser, "Service user must be created in the target account")
            assertEquals(UUID.fromString(body["userUid"] as String), serviceUser!!.uid)
        }
    }

    @Test
    fun testAccountOwnerCannotCreateApiIntegrationForAnotherAccount() {
        val owner = registerAccountOwner("api.integration.foreign@example.com", "apiintegrationforeign")
        val otherOwner = registerAccountOwner("api.integration.victim@example.com", "apiintegrationvictim")

        val exception = assertThrows<HttpClientResponseException> {
            createApiIntegrationForAccount(jwtFor(owner), otherOwner.accountUid!!, emptyMap())
        }

        assertTrue(
            exception.status == HttpStatus.FORBIDDEN || exception.status == HttpStatus.UNAUTHORIZED,
            "Expected an access denial, was ${exception.status}"
        )

        runBlocking {
            val account = accountRepository.findByUid(otherOwner.accountUid!!)!!
            assertNull(
                userRepository.findByAccountIdAndServiceUser(account.id, true),
                "No service user may appear in an account the caller does not own"
            )
        }
    }

    @Test
    fun testRootAdminDeletesApiIntegrationOfAnotherAccount() {
        val owner = registerAccountOwner("api.integration.crossdelete@example.com", "apiintegrationcrossdel")
        createApiIntegration(jwtFor(owner), emptyMap())

        val response = client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/accounts/${owner.accountUid}/api-integrations")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertEquals(HttpStatus.NO_CONTENT, response.status)

        runBlocking {
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            assertNull(userRepository.findByAccountIdAndServiceUser(account.id, true))
        }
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

    private fun deleteApiIntegration(jwt: String) =
        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/accounts/current/api-integrations").bearerAuth(jwt)
        )

    private fun jwtFor(user: UserDto): String =
        userGeneratorForSecurityPass.generateTestJwt(sub = user.uid!!.toString())

    private fun createApiIntegrationForAccount(jwt: String, accountUid: UUID, body: Map<String, Any>) =
        client.toBlocking().exchange(
            HttpRequest.POST("/v1/accounts/$accountUid/api-integrations", body)
                .header("Content-Type", "application/json")
                .bearerAuth(jwt),
            Argument.mapOf(String::class.java, Any::class.java)
        )

    private fun createApiIntegration(jwt: String, body: Map<String, Any>) =
        client.toBlocking().exchange(
            HttpRequest.POST("/v1/accounts/current/api-integrations", body)
                .header("Content-Type", "application/json")
                .bearerAuth(jwt),
            Argument.mapOf(String::class.java, Any::class.java)
        )
}
