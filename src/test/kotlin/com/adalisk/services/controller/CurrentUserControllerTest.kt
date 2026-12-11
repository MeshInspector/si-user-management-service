package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.*
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.CognitoIdentityProviderWrapper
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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class CurrentUserControllerTest {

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
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var userGroupRepository: UserGroupRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var account: Account

    lateinit var adminRole: Role

    lateinit var accountAdminRole: Role

    @MockBean(CognitoIdentityProviderWrapper::class)
    fun cognitoIdentityProviderWrapper(): CognitoIdentityProviderWrapper = mock {
        onBlocking { deleteUser(any()) } doReturn Unit
        onBlocking { disableUser(any()) } doReturn Unit
        onBlocking { enableUser(any()) } doReturn Unit
    }

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            userGroupRepository.deleteAll()
            roleRepository.deleteAll()
            groupRepository.deleteAll()
            userRepository.deleteAllExceptDefaultUsers()
            accountBillingStateRepository.deleteAll()
            accountRepository.deleteAllExceptDefaultAccounts()

            account = accountRepository.save(
                Account(
                    uid = UUID.randomUUID(),
                    accountName = "Test Account for Current User",
                    accountOwnerId = null,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )
            adminRole = Role(
                uid = UUID.randomUUID(),
                name = RoleName.ROOT_ADMIN,
                accountId = account.id,
                systemRole = true
            )
            roleRepository.save(adminRole)
            accountAdminRole = Role(
                uid = UUID.randomUUID(),
                name = RoleName.ACCOUNT_ADMIN,
                accountId = account.id,
                autoAssignToUsers = true,
                systemRole = false
            )
            roleRepository.save(accountAdminRole)

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)
        }
    }

    @Test
    fun testGetCurrentUser() {
        val adminUserUid = UUID.fromString("00000000-0000-0000-0000-0000000000ad")
        val adminUser = runBlocking {
            userRepository.findByUid(adminUserUid)
        }

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserDto>("/v1/users/current")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(response)
        assertEquals(adminUserUid, response.uid)
        assertEquals(adminUser?.firstName, response.firstName)
        assertEquals(adminUser?.lastName, response.lastName)
        assertEquals(adminUser?.email, response.email)
    }

    @Test
    fun testUpdateCurrentUser() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Current",
                lastName = "User",
                email = "current.user.update@example.com",
                accountUid = null,
                username = "currentuserupdate"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val response = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/users/current", UpdateCurrentUserDto(firstName = "Renamed", lastName = "Profile"))
                .header("Content-Type", "application/json")
                .bearerAuth(userJwt),
            UserDto::class.java
        )

        assertNotNull(response)
        assertEquals(createdUser.uid, response.uid)
        assertEquals("Renamed", response.firstName)
        assertEquals("Profile", response.lastName)
        assertEquals(createdUser.email, response.email)
    }

    @Test
    fun testUpdateCurrentUserPartialUpdateKeepsUntouchedField() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Partial",
                lastName = "Original",
                email = "current.user.partial@example.com",
                accountUid = null,
                username = "currentuserpartial"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val response = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/users/current", UpdateCurrentUserDto(firstName = "PartlyRenamed"))
                .header("Content-Type", "application/json")
                .bearerAuth(userJwt),
            UserDto::class.java
        )

        assertEquals("PartlyRenamed", response.firstName)
        assertEquals("Original", response.lastName)
    }

    @Test
    fun testUpdateCurrentUserWithBlankFirstNameReturnsBadRequest() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Blank",
                lastName = "Check",
                email = "current.user.blank@example.com",
                accountUid = null,
                username = "currentuserblank"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/users/current", UpdateCurrentUserDto(firstName = "   "))
                    .header("Content-Type", "application/json")
                    .bearerAuth(userJwt),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testUpdateCurrentUserWithTooLongNameReturnsBadRequest() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Long",
                lastName = "Check",
                email = "current.user.long@example.com",
                accountUid = null,
                username = "currentuserlong"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/users/current", UpdateCurrentUserDto(firstName = "a".repeat(256)))
                    .header("Content-Type", "application/json")
                    .bearerAuth(userJwt),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testUpdateCurrentUserUnauthenticatedReturnsUnauthorized() {
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/users/current", UpdateCurrentUserDto(firstName = "NoAuth", lastName = "User"))
                    .header("Content-Type", "application/json"),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }
}
