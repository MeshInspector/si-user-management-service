package com.adalisk.services.controller

import com.adalisk.services.client.CloudApiClient
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.config.TestCloudApiClientConfig
import com.adalisk.services.config.stubCreateProfile
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.*
import com.adalisk.services.dto.RegisterUserDto
import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.service.CognitoIdentityProviderWrapper
import com.adalisk.services.service.UserService
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import com.adalisk.services.mapper.toDto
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
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.never
import org.mockito.kotlin.reset
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.wheneverBlocking
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class UserControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    lateinit var cognitoWrapper: CognitoIdentityProviderWrapper

    @Inject
    lateinit var cloudApiClientConfig: TestCloudApiClientConfig

    private val cloudApiClientMock: CloudApiClient
        get() = cloudApiClientConfig.cloudApiClientMock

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
    lateinit var userService: UserService

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var account: Account

    lateinit var defaultAccount: Account

    lateinit var userDto: UserDto

    lateinit var roleDto: RoleDto

    lateinit var permissionDto: PermissionDto

    lateinit var adminRole: Role

    lateinit var accountAdminRole: Role

    @MockBean(CognitoIdentityProviderWrapper::class)
    fun cognitoIdentityProviderWrapper(): CognitoIdentityProviderWrapper = mock<CognitoIdentityProviderWrapper> {
        onBlocking { deleteUser(any()) } doReturn Unit
        onBlocking { disableUser(any()) } doReturn Unit
        onBlocking { enableUser(any()) } doReturn Unit
    }.also {
        cognitoWrapper = it
    }

    @BeforeEach
    fun resetBillingMock() {
        reset(cloudApiClientMock)
        stubCreateProfile(cloudApiClientMock)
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
                    accountName = "Test Account for Disable",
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
            defaultAccount = accountRepository.findById(DEFAULT_ACCOUNT_OWNER_ID) as Account

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)

            userDto = UserDto(
                firstName = "Jane",
                lastName = "Smith",
                email = "jane.smith@example.com",
                accountUid = account.uid,
                username = "testuser",
            )

            roleDto = RoleDto(
                name = "Test Role for Permissions",
                accountUid = account.uid,
                disabled = false,
                description = "Test Role for Permissions Description"
            )

            permissionDto = PermissionDto(
                name = "Test Permission",
                description = "Test Permission Description",
                code = "test.permission.code",
            )
        }
    }

    @Test
    fun testGetUsersList() {

        val userDto1 = UserDto(
            firstName = "Jane",
            lastName = "Doe",
            email = "jane.doe@example.com",
            accountUid = account.uid,
            username = "testuser"
        )

        val userDto2 = UserDto(
            firstName = "John",
            lastName = "Doe",
            email = "john.doe@example.com",
            accountUid = account.uid,
            username = "testuser"
        )

        val createdUser1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val createdUser2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/users/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<UsersListItemDto>

        assertNotNull(items)
        assertTrue(items.isNotEmpty())
        assertEquals(4, items.size)

        val createdEmails = setOf(createdUser1.email, createdUser2.email)
        val retrievedEmails = items.map { it.email }.toSet()

        assertTrue(retrievedEmails.containsAll(createdEmails)) {
            "Retrieved users do not contain all created users. Created: $createdEmails, Retrieved: $retrievedEmails"
        }
    }

    @Test
    fun testGetUsersListPagination() {
        for (i in 1..10) {
            val userDto = UserDto(
                firstName = "Jane$i",
                lastName = "Doe$i",
                email = "jane.doe$i@example.com",
                accountUid = account.uid,
                username = "testuser$i"
            )

            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                UserDto::class.java
            )
        }

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        var resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/users?page=0&size=2&searchTerm=Jane")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        var items = resp.items as List<UsersListItemDto>

        assertNotNull(items)

        assertEquals(2, items.size)
        assertEquals(2, resp.pageSize)
        assertEquals(0, resp.page)
        assertEquals(10, resp.totalCount)
        assertTrue(items[0].firstName == "Jane10")
        assertTrue(items[1].firstName == "Jane9")

        resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/users?page=4&size=2&searchTerm=Jane")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        items = resp.items as List<UsersListItemDto>
        assertNotNull(resp)

        assertEquals(2, items.size)
        assertEquals(2, resp.pageSize)
        assertEquals(4, resp.page)
        assertEquals(10, resp.totalCount)
        assertTrue(items[0].firstName == "Jane2")
        assertTrue(items[1].firstName == "Jane1")
    }

    @Test
    fun testGetUsersListSearchKeyword() {
        for (i in 1..10) {
            val userDto = UserDto(
                firstName = "Jane$i",
                lastName = "Doe$i",
                email = "jane.doe$i@example.com",
                accountUid = account.uid,
                username = "testuser$i"
            )

            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                UserDto::class.java
            )
        }

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/users?searchTerm=Jane4")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<UsersListItemDto>
        assertNotNull(resp)

        assertEquals(1, items.size)
        assertEquals(100, resp.pageSize)
        assertEquals(0, resp.page)
        assertEquals(1, resp.totalCount)
        assertTrue(items[0].firstName == "Jane4")
    }

    @Test
    fun testCreateUser() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(createdUser)
        assertEquals(userDto.firstName, createdUser.firstName)
        assertEquals(userDto.lastName, createdUser.lastName)
        assertEquals(userDto.email, createdUser.email)
        assertNotNull(createdUser.uid)
    }

    @Test
    fun testCreateUserInDefaultAccount() {
        val newUserDto = UserDto(
            firstName = userDto.firstName,
            lastName = userDto.lastName,
            email = "jane-smith@meshinspector.com",
            accountUid = null,
            username = userDto.username
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", newUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(createdUser)
        assertEquals(newUserDto.firstName, createdUser.firstName)
        assertEquals(newUserDto.lastName, createdUser.lastName)
        assertEquals(newUserDto.email, createdUser.email)
        assertNotNull(createdUser.accountUid)
        assertNotNull(createdUser.uid)
    }

    @Test
    fun testGetUserByUid() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val retrievedUser = client.toBlocking().retrieve(
            HttpRequest.GET<UserDto>("/v1/users/${createdUser.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(retrievedUser)
        assertEquals(createdUser.uid, retrievedUser.uid)
        assertEquals(createdUser.firstName, retrievedUser.firstName)
        assertEquals(createdUser.lastName, retrievedUser.lastName)
        assertEquals(createdUser.email, retrievedUser.email)
        assertEquals(createdUser.accountUid, retrievedUser.accountUid)
    }

    @Test
    fun testUpdateUser() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val updatedUserDto = UserDto(
            firstName = "Updated Jane",
            lastName = "Updated Doe",
            email = "updated.jane.doe@example.com",
            accountUid = account.uid,
            disabled = true,
            uid = createdUser.uid,
            username = "testuser"
        )

        val updatedUser = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/users/${createdUser.uid}", updatedUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(updatedUser)
        assertEquals(createdUser.uid, updatedUser.uid)
        assertEquals(updatedUserDto.firstName, updatedUser.firstName)
        assertEquals(updatedUserDto.lastName, updatedUser.lastName)
        assertNotEquals(updatedUserDto.email, updatedUser.email)
        assertEquals(updatedUserDto.disabled, updatedUser.disabled)
        assertEquals(updatedUserDto.accountUid, updatedUser.accountUid)
    }

    @Test
    fun testUpdateUserAccount() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userInitialRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertEquals(1, userInitialRoles.assignedRoles.size)

        val roleDto = RoleDto(
            name = "Test Role for Account Change",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role for Account Change"
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val userRolesBefore = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertEquals(2, userRolesBefore.assignedRoles.size)
        assertTrue(userRolesBefore.assignedRoles.any { it.uid == createdRole.uid })

        val updatedUserDto = UserDto(
            firstName = createdUser.firstName,
            lastName = createdUser.lastName,
            email = createdUser.email,
            accountUid = defaultAccount.uid, // Change to default account
            disabled = createdUser.disabled,
            uid = createdUser.uid,
            username = createdUser.username
        )

        val updatedUser = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/users/${createdUser.uid}", updatedUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Verify the user's account has changed
        assertNotNull(updatedUser)
        assertEquals(createdUser.uid, updatedUser.uid)
        assertEquals(defaultAccount.uid, updatedUser.accountUid)
        assertNotEquals(account.uid, updatedUser.accountUid)

        val retrievedUser = client.toBlocking().retrieve(
            HttpRequest.GET<UserDto>("/v1/users/${createdUser.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(retrievedUser)
        assertEquals(createdUser.uid, retrievedUser.uid)
        assertEquals(defaultAccount.uid, retrievedUser.accountUid)
        assertNotEquals(account.uid, retrievedUser.accountUid)

        // Verify that roles were reset (user should have no roles after account change)
        val userRolesAfter = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        // The user should have default roles assigned to the new account
        // The role from the previous account should not be present
        assertFalse(userRolesAfter.assignedRoles.any { it.uid == createdRole.uid })
    }

    @Test
    fun testDeleteUser() {
        val newUserDto = UserDto(
            firstName = userDto.firstName,
            lastName = userDto.lastName,
            email = "jane-smith@meshinspector.com",
            accountUid = null,
            username = userDto.username
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", newUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val response = client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/${createdUser.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertEquals(HttpStatus.NO_CONTENT, response.status)

        val user = runBlocking {
            userRepository.findByUid(createdUser.uid!!)
        }
        verifyBlocking(cognitoWrapper) { deleteUser("testuser") }
        assertNull(user, "User should not exist after deletion")
        assertNull(runBlocking { accountRepository.findByUid(createdUser.accountUid!!) }, "The last user's account should be deleted")
    }

    @Test
    fun testDeleteUserFailsWhenAccountHasOtherUsers() {
        val ownerDto = UserDto(
            firstName = "Owner",
            lastName = "User",
            email = "owner.user@example.com",
            accountUid = account.uid,
            username = "owneruser"
        )
        val createdOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", ownerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val createdAdditionalUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE<Any>("/v1/users/${createdOwner.uid}")
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        val errorBody = exception.response.getBody(String::class.java).orElse("")
        assertTrue(errorBody.contains("Cannot delete user"))

        val stillOwner = runBlocking { userRepository.findByUid(createdOwner.uid!!) }
        assertNotNull(stillOwner)
    }

    @Test
    fun testGetUserRoles() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Test Role 1",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 1 Description"
        )

        val roleDto2 = RoleDto(
            name = "Test Role 2",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 2 Description"
        )

        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val createdRole2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole1.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole2.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val userRolesDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertNotNull(userRolesDto)
        assertEquals(3, userRolesDto.assignedRoles.size)
        assertEquals(2, userRolesDto.availableRoles.size)

        val roleNames = userRolesDto.assignedRoles.map { it.name }.toSet()
        val expectedRoleNames = setOf(createdRole1.name, createdRole2.name)

        assertTrue(roleNames.containsAll(expectedRoleNames)) {
            "Retrieved roles do not contain all assigned roles. Expected: $expectedRoleNames, Got: $roleNames"
        }
    }

    @Test
    fun testGetUserRolesForbiddenForNonRootUser() {
        val (accountOwner, regularUser) = createAccountOwnerAndRegularUser()

        val nonRootJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<UserRolesDto>("/v1/users/${accountOwner.uid}/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(nonRootJwt),
                UserRolesDto::class.java
            )
        }

        // Non-root user without ACCOUNT_ADMIN is denied: framework may return 403 Forbidden or 401 Unauthorized
        assertTrue(exception.status == HttpStatus.FORBIDDEN || exception.status == HttpStatus.UNAUTHORIZED) {
            "Expected FORBIDDEN or UNAUTHORIZED but was ${exception.status}"
        }
    }

    @Test
    fun testGetUserRolesAllowedForAccountAdminInSameAccount() {
        val accountAdminPermission = ensureAccountAdminPermission()

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${accountAdminRole.uid}/permissions/${accountAdminPermission.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val accountAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto.copy(email = "account.admin@example.com", username = "accountadmin"))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val targetUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto.copy(email = "target.user@example.com", username = "targetuser"))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountAdminUser.uid!!.toString())

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${targetUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            UserRolesDto::class.java
        )

        assertNotNull(response)
        assertEquals(targetUser.uid, response.userUid)
    }

    @Test
    fun testAssignAndUnassignRoleToUser() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto = RoleDto(
            name = "Test Role for Assignment",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role for Assignment Description"
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        var userRolesDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertNotNull(userRolesDto)
        assertEquals(2, userRolesDto.assignedRoles.size)
        assertTrue(userRolesDto.assignedRoles.any { it.name == createdRole.name })

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/${createdUser.uid}/roles/${createdRole.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        userRolesDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertNotNull(userRolesDto)
        assertEquals(1, userRolesDto.assignedRoles.size)
    }

    @Test
    fun testGetUserGroups() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val groupDto1 = GroupDto(
            name = "Test Group 1",
            accountUid = account.uid,
            disabled = false
        )

        val groupDto2 = GroupDto(
            name = "Test Group 2",
            accountUid = account.uid,
            disabled = false
        )

        val createdGroup1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val createdGroup2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/groups/${createdGroup1.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/groups/${createdGroup2.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val userGroupsDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserGroupsDto>("/v1/users/${createdUser.uid}/groups")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserGroupsDto::class.java
        )

        assertNotNull(userGroupsDto)
        assertEquals(2, userGroupsDto.assignedGroups.size)

        val groupNames = userGroupsDto.assignedGroups.map { it.name }.toSet()
        val expectedGroupNames = setOf(createdGroup1.name, createdGroup2.name)

        assertTrue(groupNames.containsAll(expectedGroupNames)) {
            "Retrieved groups do not contain all assigned groups. Expected: $expectedGroupNames, Got: $groupNames"
        }
    }

    @Test
    fun testGetUserGroupsForbiddenForNonRootUser() {
        val (accountOwner, regularUser) = createAccountOwnerAndRegularUser()

        val nonRootJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<UserGroupsDto>("/v1/users/${accountOwner.uid}/groups")
                    .header("Accept", "application/json")
                    .bearerAuth(nonRootJwt),
                UserGroupsDto::class.java
            )
        }

        // Non-root user without ACCOUNT_ADMIN is denied: framework may return 403 Forbidden or 401 Unauthorized
        assertTrue(exception.status == HttpStatus.FORBIDDEN || exception.status == HttpStatus.UNAUTHORIZED) {
            "Expected FORBIDDEN or UNAUTHORIZED but was ${exception.status}"
        }
    }

    @Test
    fun testGetUserGroupsAllowedForAccountAdminInSameAccount() {
        val accountAdminPermission = ensureAccountAdminPermission()

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${accountAdminRole.uid}/permissions/${accountAdminPermission.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val accountAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto.copy(email = "account.admin2@example.com", username = "accountadmin2"))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val targetUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto.copy(email = "target.user2@example.com", username = "targetuser2"))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountAdminUser.uid!!.toString())

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserGroupsDto>("/v1/users/${targetUser.uid}/groups")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            UserGroupsDto::class.java
        )

        assertNotNull(response)
        assertEquals(targetUser.uid, response.userUid)
    }

    @Test
    fun testAddAndRemoveUserFromGroup() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val groupDto = GroupDto(
            name = "Test Group for Assignment",
            accountUid = account.uid,
            disabled = false
        )

        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/groups/${createdGroup.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        var userGroupsDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserGroupsDto>("/v1/users/${createdUser.uid}/groups")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserGroupsDto::class.java
        )

        assertNotNull(userGroupsDto)
        assertEquals(1, userGroupsDto.assignedGroups.size)
        assertEquals(createdGroup.name, userGroupsDto.assignedGroups[0].name)

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/${createdUser.uid}/groups/${createdGroup.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        userGroupsDto = client.toBlocking().retrieve(
            HttpRequest.GET<UserGroupsDto>("/v1/users/${createdUser.uid}/groups")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserGroupsDto::class.java
        )

        assertNotNull(userGroupsDto)
        assertEquals(0, userGroupsDto.assignedGroups.size)
    }

    private fun ensureAccountAdminPermission(): PermissionDto {
        val existing = runBlocking {
            permissionRepository.findByCodeInList(listOf("account_admin"))
        }.firstOrNull()

        if (existing != null) {
            return existing.toDto()
        }

        return client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", PermissionDto(
                name = "Account Admin",
                code = "account_admin",
                description = "Account Admin Permission",
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )
    }

    private fun createAccountOwnerAndRegularUser(): Pair<UserDto, UserDto> {
        val accountOwnerDto = userDto.copy(
            firstName = "Account",
            lastName = "Owner",
            email = "account.owner@example.com",
            accountUid = null,
            username = "accountowner"
        )
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", accountOwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Use a restricted account with a non-admin role so regularUser is authenticated but has neither ROOT_ADMIN nor ACCOUNT_ADMIN.
        // A user with no roles gets 401 UNAUTHORIZED; with a non-admin role they get 403 FORBIDDEN as expected.
        val restrictedAccount = runBlocking {
            accountRepository.save(
                Account(
                    uid = UUID.randomUUID(),
                    accountName = "Restricted Test Account",
                    accountOwnerId = null,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )
        }
        runBlocking {
            roleRepository.save(
                Role(
                    uid = UUID.randomUUID(),
                    name = "Member",
                    accountId = restrictedAccount.id,
                    systemRole = false,
                    autoAssignToUsers = true
                )
            )
        }

        val regularUserDto = userDto.copy(
            firstName = "Regular",
            lastName = "User",
            email = "regular.user@example.com",
            accountUid = restrictedAccount.uid,
            username = "regularuser"
        )
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", regularUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        return accountOwner to regularUser
    }

    @Test
    fun testSystemUserOperations() {
        // Create a system user directly in the database
        val systemUser = runBlocking {
            userRepository.save(
                User(
                    uid = UUID.randomUUID(),
                    firstName = "System",
                    lastName = "User",
                    email = "system.user@example.com",
                    accountId = account.id,
                    disabled = false,
                    systemUser = true,
                    username = "testuser"
                )
            )
        }

        // Try to update the system user
        val updatedUserDto = UserDto(
            firstName = "Updated System",
            lastName = "Updated User",
            email = "updated.system.user@example.com",
            accountUid = account.uid,
            disabled = false,
            uid = systemUser.uid,
            username = "testuser"
        )
        var exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PUT("/v1/users/${systemUser.uid}", updatedUserDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        var errorBody = exception.response.getBody(String::class.java).orElse(null)

        assertTrue(errorBody.contains("Cannot update system user"))

        // Try to disable the system user
        val statusUpdateDto = UserStatusUpdateDto(enabled = false)
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/users/${systemUser.uid}", statusUpdateDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot change status of system user"))

        // Try to delete the system user
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE("/v1/users/${systemUser.uid}", "")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot delete system user"))

        // Verify that the system user still exists in the database
        val retrievedUser = runBlocking {
            userRepository.findByUid(systemUser.uid)
        }
        assertNotNull(retrievedUser)
        assertEquals(systemUser.uid, retrievedUser?.uid)
        assertEquals(systemUser.firstName, retrievedUser?.firstName)
        assertEquals(systemUser.lastName, retrievedUser?.lastName)
        assertEquals(systemUser.email, retrievedUser?.email)
        assertEquals(systemUser.systemUser, retrievedUser?.systemUser)
        assertTrue(retrievedUser?.systemUser == true)
    }

    @Test
    fun testGetEffectiveUsersPermissions() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${createdRole.uid}/permissions/${createdPermission.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val permissionsDto = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertNotNull(permissionsDto)
        assertEquals(createdUser.uid, permissionsDto.userUid)
        assertEquals(1, permissionsDto.permissions.size)
        assertEquals(createdPermission.uid, permissionsDto.permissions[0].permissionUid)
        assertEquals(createdPermission.code, permissionsDto.permissions[0].permissionCode)
    }

    @Test
    fun testGetEffectivePermissionsReturnsTopRoleByPriority() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val highestPriorityRole = runBlocking {
            val user = userRepository.findByUid(createdUser.uid!!)!!
            val lowPriorityRole = roleRepository.save(
                Role(uid = UUID.randomUUID(), name = "Low Priority Role", accountId = account.id, priority = 10)
            )
            val highPriorityRole = roleRepository.save(
                Role(uid = UUID.randomUUID(), name = "High Priority Role", accountId = account.id, priority = 30)
            )
            val midPriorityRole = roleRepository.save(
                Role(uid = UUID.randomUUID(), name = "Mid Priority Role", accountId = account.id, priority = 20)
            )
            listOf(lowPriorityRole, highPriorityRole, midPriorityRole).forEach { role ->
                userRoleRepository.save(UserRole(userId = user.id, roleId = role.id))
            }
            highPriorityRole
        }

        val permissionsDto = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertNotNull(permissionsDto.topRole)
        assertEquals(highestPriorityRole.uid, permissionsDto.topRole!!.uid)
        assertEquals(highestPriorityRole.name, permissionsDto.topRole!!.name)
    }

    @Test
    fun testDisabledUserHasNoPermissions() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${createdRole.uid}/permissions/${createdPermission.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser.uid}/roles/${createdRole.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        runBlocking {
            val user = userRepository.findByUid(createdUser.uid!!)
            user?.disabled = true
            userRepository.update(user!!)
        }

        val permissionsDto = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertNotNull(permissionsDto)
        assertEquals(createdUser.uid, permissionsDto.userUid)
        assertTrue(permissionsDto.disabled)
        assertEquals(0, permissionsDto.permissions.size)
    }

    @Test
    fun testGetEffectivePermissionsReturnsBillingState() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val billingState = runBlocking {
            accountBillingStateRepository.deleteByAccountId(account.id)
            accountBillingStateRepository.save(
                AccountBillingState(
                    accountId = account.id,
                    planCode = "PLAN_PRO",
                    planName = "Pro",
                    billingPlanStatus = BillingPlanStatus.ACTIVE,
                    accessStatus = AccessStatus.ACTIVE,
                    canPerformBillableOperations = true,
                    balanceSnapshot = BigDecimal("99.50"),
                )
            )
        }

        val permissionsDto = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertNotNull(permissionsDto)
        assertEquals(createdUser.uid, permissionsDto.userUid)
        assertNotNull(permissionsDto.billingState)
        val billingStateDto = permissionsDto.billingState!!
        assertEquals(billingState.planCode, billingStateDto.planCode)
        assertEquals(billingState.planName, billingStateDto.planName)
        assertEquals(billingState.billingPlanStatus, billingStateDto.billingPlanStatus)
        assertEquals(billingState.accessStatus, billingStateDto.accessStatus)
        assertEquals(billingState.canPerformBillableOperations, billingStateDto.canPerformBillableOperations)
        assertEquals(0, billingState.balanceSnapshot!!.compareTo(billingStateDto.balanceSnapshot))
        assertNull(billingStateDto.planExpiryDate)
    }

    @Test
    fun testGetUsersByUids() {
        val userDto1 = UserDto(
            firstName = "Jane",
            lastName = "Doe",
            email = "jane.doe@example.com",
            accountUid = account.uid,
            username = "testuser1"
        )

        val userDto2 = UserDto(
            firstName = "John",
            lastName = "Doe",
            email = "john.doe@example.com",
            accountUid = account.uid,
            username = "testuser2"
        )

        val userDto3 = UserDto(
            firstName = "Alice",
            lastName = "Smith",
            email = "alice.smith@example.com",
            accountUid = account.uid,
            username = "testuser3"
        )

        val createdUser1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val createdUser3 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto3)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val requestDto = UserUidsRequestDto(
            uids = listOf(createdUser1.uid!!, createdUser3.uid!!)
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/by-uids", requestDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            Argument.of(UsersListResponse::class.java)
        )

        assertNotNull(response)
        assertEquals(2, response.items.size)

        val returnedUids = response.items.map { it.uid }.toSet()
        val expectedUids = setOf(createdUser1.uid, createdUser3.uid)
        assertEquals(expectedUids, returnedUids)

        val user1 = response.items.find { it.uid == createdUser1.uid }
        assertNotNull(user1)
        assertEquals(createdUser1.firstName, user1?.firstName)
        assertEquals(createdUser1.lastName, user1?.lastName)
        assertEquals(createdUser1.email, user1?.email)

        val user3 = response.items.find { it.uid == createdUser3.uid }
        assertNotNull(user3)
        assertEquals(createdUser3.firstName, user3?.firstName)
        assertEquals(createdUser3.lastName, user3?.lastName)
        assertEquals(createdUser3.email, user3?.email)
    }

    @Test
    fun testGetUsersByUidsEmptyList() {
        val requestDto = UserUidsRequestDto(
            uids = emptyList()
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/users/by-uids", requestDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(UsersListResponse::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testGetUsersByUidsNonExistent() {
        val nonExistentUid1 = UUID.randomUUID()
        val nonExistentUid2 = UUID.randomUUID()
        val requestDto = UserUidsRequestDto(
            uids = listOf(nonExistentUid1, nonExistentUid2)
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/by-uids", requestDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            Argument.of(UsersListResponse::class.java)
        )

        assertNotNull(response)
        assertEquals(0, response.items.size)
    }

    @Test
    fun testAccountAdminCanUpdateUserInOwnAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.update@example.com",
                accountUid = null,
                username = "accountownerupdate"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.update@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserupdate"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val updateDto = UserDto(
            firstName = "Updated",
            lastName = "Member",
            email = memberUser.email,
            accountUid = accountOwner.accountUid,
            username = memberUser.username,
            disabled = false
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/users/${memberUser.uid}", updateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt),
            UserDto::class.java
        )

        assertEquals("Updated", response.firstName)
        assertEquals("Member", response.lastName)
        assertEquals(memberUser.accountUid, response.accountUid)
    }

    @Test
    fun testAccountAdminCannotUpdateUserFromOtherAccount() {
        val account1Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account1",
                lastName = "Owner",
                email = "account1.owner.update@example.com",
                accountUid = null,
                username = "account1ownerupdate"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account2User = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account2",
                lastName = "User",
                email = "account2.user.update@example.com",
                accountUid = null,
                username = "account2userupdate"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = account1Owner.uid!!.toString())
        val updateDto = UserDto(
            firstName = "Updated",
            lastName = "Other",
            email = account2User.email,
            accountUid = account2User.accountUid,
            username = account2User.username,
            disabled = false
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.PUT("/v1/users/${account2User.uid}", updateDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(accountAdminJwt),
                UserDto::class.java
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun testAccountAdminCannotChangeUserAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.change@example.com",
                accountUid = null,
                username = "accountownerchange"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val otherAccountUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Other",
                lastName = "Account",
                email = "other.account.change@example.com",
                accountUid = null,
                username = "otheraccountchange"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.change@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserchange"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val updateDto = UserDto(
            firstName = memberUser.firstName,
            lastName = memberUser.lastName,
            email = memberUser.email,
            accountUid = otherAccountUser.accountUid,
            username = memberUser.username,
            disabled = memberUser.disabled
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.PUT("/v1/users/${memberUser.uid}", updateDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(accountAdminJwt),
                UserDto::class.java
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun testAccountAdminCanDisableUserInOwnAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.disable@example.com",
                accountUid = null,
                username = "accountownerdisable"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.disable@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserdisable"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/users/${memberUser.uid}", UserStatusUpdateDto(enabled = false))
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt),
            UserDto::class.java
        )

        assertTrue(response.disabled)
        assertEquals(memberUser.uid, response.uid)
    }

    @Test
    fun testAccountAdminCanDeleteUserInOwnAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.delete@example.com",
                accountUid = null,
                username = "accountownerdelete"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.delete@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserdelete"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountOwnerUid = requireNotNull(accountOwner.uid)
        val memberUserUid = requireNotNull(memberUser.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwnerUid.toString())
        val response = client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/$memberUserUid")
                .bearerAuth(accountAdminJwt)
        )

        assertEquals(HttpStatus.NO_CONTENT, response.status)

        val deletedUser = runBlocking { userRepository.findByUid(memberUserUid) }
        assertNull(deletedUser)
    }

    @Test
    fun testAccountAdminCannotDeleteUserFromOtherAccount() {
        val account1Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account1",
                lastName = "Owner",
                email = "account1.owner.delete@example.com",
                accountUid = null,
                username = "account1ownerdelete"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account2User = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account2",
                lastName = "User",
                email = "account2.user.delete@example.com",
                accountUid = null,
                username = "account2userdelete"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account1OwnerUid = requireNotNull(account1Owner.uid)
        val account2UserUid = requireNotNull(account2User.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = account1OwnerUid.toString())
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange<Any, Any>(
                HttpRequest.DELETE<Any>("/v1/users/$account2UserUid")
                    .bearerAuth(accountAdminJwt)
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun testAccountAdminCanAssignAndUnassignRoleInOwnAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.role@example.com",
                accountUid = null,
                username = "accountownerrole"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.role@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserrole"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto = RoleDto(
            name = "Account Role",
            accountUid = accountOwner.accountUid!!,
            disabled = false,
            description = "Role for account admin role test"
        )
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val accountOwnerUid = requireNotNull(accountOwner.uid)
        val memberUserUid = requireNotNull(memberUser.uid)
        val roleUid = requireNotNull(createdRole.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwnerUid.toString())

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/$memberUserUid/roles/$roleUid", "")
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt)
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/$memberUserUid/roles/$roleUid")
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt)
        )
    }

    @Test
    fun testAccountAdminCannotAssignRoleFromOtherAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.role.other@example.com",
                accountUid = null,
                username = "accountownerroleother"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.role.other@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberuserroleother"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val otherAccountUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Other",
                lastName = "Account",
                email = "other.account.role@example.com",
                accountUid = null,
                username = "otheraccountrole"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto = RoleDto(
            name = "Other Account Role",
            accountUid = otherAccountUser.accountUid!!,
            disabled = false,
            description = "Role for other account"
        )
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val accountOwnerUid = requireNotNull(accountOwner.uid)
        val memberUserUid = requireNotNull(memberUser.uid)
        val roleUid = requireNotNull(createdRole.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwnerUid.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange<Any, Any>(
                HttpRequest.POST<Any>("/v1/users/$memberUserUid/roles/$roleUid", "")
                    .header("Content-Type", "application/json")
                    .bearerAuth(accountAdminJwt)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testAccountAdminCanAddAndRemoveUserFromGroupInOwnAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.group@example.com",
                accountUid = null,
                username = "accountownergroup"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.group@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberusergroup"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val groupDto = GroupDto(
            name = "Account Group",
            accountUid = accountOwner.accountUid!!,
            disabled = false
        )
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val accountOwnerUid = requireNotNull(accountOwner.uid)
        val memberUserUid = requireNotNull(memberUser.uid)
        val groupUid = requireNotNull(createdGroup.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwnerUid.toString())

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/$memberUserUid/groups/$groupUid", "")
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt)
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/users/$memberUserUid/groups/$groupUid")
                .header("Content-Type", "application/json")
                .bearerAuth(accountAdminJwt)
        )
    }

    @Test
    fun testAccountAdminCannotAddUserToGroupFromOtherAccount() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.group.other@example.com",
                accountUid = null,
                username = "accountownergroupother"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Member",
                lastName = "User",
                email = "member.user.group.other@example.com",
                accountUid = accountOwner.accountUid,
                username = "memberusergroupother"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val otherAccountUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Other",
                lastName = "Account",
                email = "other.account.group@example.com",
                accountUid = null,
                username = "otheraccountgroup"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val groupDto = GroupDto(
            name = "Other Account Group",
            accountUid = otherAccountUser.accountUid!!,
            disabled = false
        )
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val accountOwnerUid = requireNotNull(accountOwner.uid)
        val memberUserUid = requireNotNull(memberUser.uid)
        val groupUid = requireNotNull(createdGroup.uid)
        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwnerUid.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange<Any, Any>(
                HttpRequest.POST<Any>("/v1/users/$memberUserUid/groups/$groupUid", "")
                    .header("Content-Type", "application/json")
                    .bearerAuth(accountAdminJwt)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testUpdateUserAppName() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountBefore = runBlocking { accountRepository.findByUid(createdUser.accountUid!!) }
        assertNotNull(accountBefore)
        assertEquals(AppName.SMILEINSPECTOR, accountBefore!!.appName)

        val ex = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.POST<UpdateAppNameDto>("/v1/users/${createdUser.uid}/appname", UpdateAppNameDto(AppName.MESHINSPECTOR))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer wrong-token"),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.status)

        val responseUpdate = client.toBlocking().exchange(
            HttpRequest.POST<UpdateAppNameDto>("/v1/users/${createdUser.uid}/appname", UpdateAppNameDto(AppName.MESHINSPECTOR))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            Argument.of(String::class.java)
        )
        assertEquals(HttpStatus.NO_CONTENT, responseUpdate.status)

        val accountAfter = runBlocking { accountRepository.findByUid(createdUser.accountUid!!) }
        assertNotNull(accountAfter)
        assertEquals(AppName.MESHINSPECTOR, accountAfter!!.appName)
    }

    @Test
    fun testSearchUsersByUserUid() {
        val userDto1 = UserDto(
            firstName = "Alice",
            lastName = "Johnson",
            email = "alice.johnson@example.com",
            accountUid = account.uid,
            username = "Alice Johnson"
        )
        val userDto2 = UserDto(
            firstName = "Bob",
            lastName = "Williams",
            email = "bob.williams@example.com",
            accountUid = account.uid,
            username = "Bob Williams"
        )

        val createdUser1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val createdUser2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/users/?searchTerm=" + createdUser1.uid)
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<UsersListItemDto>
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.uid == createdUser1.uid.toString() })
        assertTrue(items.any { it.email == createdUser1.email })
        assertFalse(items.any { it.email == createdUser2.email })
    }

    @Test
    fun testFirstUserGetsAccountAdminRoleAndSecondUserGetsOnlyDefaultRole() {
        // Register first user in a new account (accountUid = null)
        val firstUserDto = UserDto(
            firstName = "First",
            lastName = "User",
            email = "first.user@example.com",
            accountUid = null,
            username = "firstuser"
        )
        val firstUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", firstUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(firstUser)
        assertNotNull(firstUser.accountUid)

        // Check that first user has Account Admin role
        val firstUserRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${firstUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertNotNull(firstUserRoles)
        assertTrue(firstUserRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "First user should have ACCOUNT_ADMIN role. Assigned roles: ${firstUserRoles.assignedRoles.map { it.name }}"
        }

        // Register second user in the same account
        val secondUserDto = UserDto(
            firstName = "Second",
            lastName = "User",
            email = "second.user@example.com",
            accountUid = firstUser.accountUid,
            username = "seconduser"
        )
        val secondUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", secondUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(secondUser)
        assertEquals(firstUser.accountUid, secondUser.accountUid)

        // Check that second user has Default Role but NOT Account Admin role
        val secondUserRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${secondUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertNotNull(secondUserRoles)
        assertFalse(secondUserRoles.assignedRoles.any { it.name == RoleName.TECHNICIAN }) {
            "Non-owner second user should NOT have Technician. Assigned roles: ${secondUserRoles.assignedRoles.map { it.name }}"
        }
        assertFalse(secondUserRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "Second user should NOT have ACCOUNT_ADMIN role. Assigned roles: ${secondUserRoles.assignedRoles.map { it.name }}"
        }
    }

    @Test
    fun testRoleTemplatesWithAccountChange() {
        val managerTemplate = RoleTemplateDto(
            roleName = "Manager",
            roleDescription = "Manager role for account owners",
            autoAssignToUsers = false,
            autoAssignToGroups = false,
            defaultRole = true,
            systemRole = false
        )

        val createdManagerTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", managerTemplate)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )
        assertNotNull(createdManagerTemplate.uid)

        val developerTemplate = RoleTemplateDto(
            roleName = "Developer",
            roleDescription = "Developer role for all users",
            autoAssignToUsers = true,
            autoAssignToGroups = false,
            defaultRole = false,
            systemRole = false
        )

        val createdDeveloperTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", developerTemplate)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )
        assertNotNull(createdDeveloperTemplate.uid)

        // Register first user with manager role
        val firstUserRegisterDto = RegisterUserDto(
            firstName = "First",
            lastName = "User",
            email = "first.registeruser@example.com",
            accountUid = null,
            username = "firstregisteruser",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val firstUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", firstUserRegisterDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(firstUser)
        assertNotNull(firstUser.accountUid)

        // Create Developer role from template in first user's account
        val developerRoleDto = RoleDto(
            name = "Developer",
            accountUid = firstUser.accountUid!!,
            disabled = false
        )

        val createdDeveloperRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/from-template/${createdDeveloperTemplate.uid}", developerRoleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )
        assertNotNull(createdDeveloperRole.uid)

        // Check first user's roles
        val firstUserRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${firstUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val firstUserRoleNames = firstUserRoles.assignedRoles.map { it.name }.toSet()
        assertTrue(firstUserRoleNames.contains(RoleName.ACCOUNT_ADMIN)) {
            "First user should have Account Administrator. Roles: $firstUserRoleNames"
        }
        assertTrue(firstUserRoleNames.contains(RoleName.TECHNICIAN)) {
            "Technician is a default role, so owner should have it. Roles: $firstUserRoleNames"
        }
        assertTrue(firstUserRoleNames.contains("Manager")) {
            "First user should have Manager. Roles: $firstUserRoleNames"
        }
        assertTrue(firstUserRoleNames.contains("Developer")) {
            "First user should have Developer. Roles: $firstUserRoleNames"
        }

        // Register second user in different account
        val secondUserRegisterDto = RegisterUserDto(
            firstName = "Second",
            lastName = "User",
            email = "second.registeruser@example.com",
            accountUid = null,
            username = "secondregisteruser",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val secondUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", secondUserRegisterDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(secondUser)
        assertNotNull(secondUser.accountUid)
        assertNotEquals(firstUser.accountUid, secondUser.accountUid)

        // Change second user's account to first user's account
        val updatedSecondUserDto = UserDto(
            firstName = secondUser.firstName,
            lastName = secondUser.lastName,
            email = secondUser.email,
            accountUid = firstUser.accountUid,
            disabled = false,
            uid = secondUser.uid,
            username = secondUser.username
        )

        val updatedSecondUser = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/users/${secondUser.uid}", updatedSecondUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertEquals(firstUser.accountUid, updatedSecondUser.accountUid)

        // Check second user's roles (should have Default Role and Developer only)
        val secondUserRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${secondUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val secondUserRoleNames = secondUserRoles.assignedRoles.map { it.name }.toSet()
        assertFalse(secondUserRoleNames.contains(RoleName.TECHNICIAN)) {
            "Non-owner second user should NOT have Technician. Roles: $secondUserRoleNames"
        }
        assertTrue(secondUserRoleNames.contains("Developer")) {
            "Second user should have Developer (autoAssignToUsers=true). Roles: $secondUserRoleNames"
        }
        assertFalse(secondUserRoleNames.contains(RoleName.ACCOUNT_ADMIN)) {
            "Second user should NOT have Account Administrator. Roles: $secondUserRoleNames"
        }
        assertFalse(secondUserRoleNames.contains("Manager")) {
            "Second user should NOT have Manager (defaultRole=true but not owner). Roles: $secondUserRoleNames"
        }
    }

    @Test
    fun testRoleTemplateAutoUpgradePermissions() {
        val permission1Dto = PermissionDto(
            name = "Test Permission 1",
            description = "First test permission for auto upgrade",
            code = "test.permission.auto.upgrade.1"
        )

        val createdPermission1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permission1Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        val autoUpgradeTemplate = RoleTemplateDto(
            roleName = "Auto Upgrade Role",
            roleDescription = "Role template with auto upgrade permissions",
            autoAssignToUsers = true,
            autoAssignToGroups = false,
            defaultRole = true,
            systemRole = false,
            autoUpgradePermissionList = true
        )

        val createdTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", autoUpgradeTemplate)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )
        assertNotNull(createdTemplate.uid)

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/role-templates/${createdTemplate.uid}/permissions/${createdPermission1.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        // Create user (account will be created automatically with default role)
        val testUserDto = UserDto(
            firstName = "Auto",
            lastName = "Upgrade",
            email = "auto.upgrade@example.com",
            accountUid = null,
            username = "autoupgrade"
        )

        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", testUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(createdUser)
        assertNotNull(createdUser.accountUid)

        // Check that role from template appeared on user
        val userRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val autoUpgradeRole = userRoles.assignedRoles.find { it.name == "Auto Upgrade Role" }
        assertNotNull(autoUpgradeRole) {
            "User should have 'Auto Upgrade Role'. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }

        // Check effective permissions - should contain permission1
        var effectivePermissions = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertNotNull(effectivePermissions)
        assertEquals(createdUser.uid, effectivePermissions.userUid)
        assertTrue(effectivePermissions.permissions.any { it.permissionCode == permission1Dto.code }) {
            "User should have permission1. Permissions: ${effectivePermissions.permissions.map { it.permissionCode }}"
        }

        val permission2Dto = PermissionDto(
            name = "Test Permission 2",
            description = "Second test permission for auto upgrade",
            code = "test.permission.auto.upgrade.2"
        )

        val createdPermission2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permission2Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        // another permission
        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/role-templates/${createdTemplate.uid}/permissions/${createdPermission2.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        // Check effective permissions - should contain both permissions
        effectivePermissions = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertTrue(effectivePermissions.permissions.any { it.permissionCode == permission1Dto.code }) {
            "User should still have permission1. Permissions: ${effectivePermissions.permissions.map { it.permissionCode }}"
        }
        assertTrue(effectivePermissions.permissions.any { it.permissionCode == permission2Dto.code }) {
            "User should now have permission2. Permissions: ${effectivePermissions.permissions.map { it.permissionCode }}"
        }

        // Remove first permission from template
        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/role-templates/${createdTemplate.uid}/permissions/${createdPermission1.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        // Check effective permissions - should only contain permission2
        effectivePermissions = runBlocking {
            userService.getUserEffectivePermissions(createdUser.uid!!)
        }

        assertFalse(effectivePermissions.permissions.any { it.permissionCode == permission1Dto.code }) {
            "User should no longer have permission1. Permissions: ${effectivePermissions.permissions.map { it.permissionCode }}"
        }
        assertTrue(effectivePermissions.permissions.any { it.permissionCode == permission2Dto.code }) {
            "User should still have permission2. Permissions: ${effectivePermissions.permissions.map { it.permissionCode }}"
        }
    }

    @Test
    fun testCreateUserWithRoleUids() {
        // Create roles in account
        val role1Dto = RoleDto(
            name = "Test Role 1",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 1 Description"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", role1Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val role2Dto = RoleDto(
            name = "Test Role 2",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 2 Description"
        )
        val createdRole2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", role2Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        // Create user with roleUids
        val userWithRolesDto = UserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.user.with.roles@example.com",
            accountUid = account.uid,
            username = "testuserwithroles",
            roleUids = listOf(createdRole1.uid!!, createdRole2.uid!!)
        )

        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userWithRolesDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        assertNotNull(createdUser)
        assertEquals(userWithRolesDto.email, createdUser.email)

        // Check that roles are assigned
        val userRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val assignedRoleUids = userRoles.assignedRoles.map { it.uid }.toSet()
        assertTrue(assignedRoleUids.contains(createdRole1.uid)) {
            "User should have role 1. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
        assertTrue(assignedRoleUids.contains(createdRole2.uid)) {
            "User should have role 2. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
    }

    @Test
    fun testRegisterUserWithRoleUids() {
        // Create account first
        val accountDto = AccountDto(
            accountName = "Test Account for Role Registration",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        // Create roles in the account
        val role1Dto = RoleDto(
            name = "Registration Role 1",
            accountUid = createdAccount.uid!!,
            disabled = false,
            description = "Role for registration test 1"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", role1Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val role2Dto = RoleDto(
            name = "Registration Role 2",
            accountUid = createdAccount.uid!!,
            disabled = false,
            description = "Role for registration test 2"
        )
        val createdRole2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", role2Dto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        // Register user with roleUids
        val registerUserDto = RegisterUserDto(
            firstName = "Registered",
            lastName = "User",
            email = "registered.user@example.com",
            accountUid = createdAccount.uid,
            username = "registereduser",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID(),
            roleUids = listOf(createdRole1.uid!!, createdRole2.uid!!)
        )

        val registeredUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(registeredUser)
        assertEquals(registerUserDto.email, registeredUser.email)
        assertEquals(createdAccount.uid, registeredUser.accountUid)

        // Check that roles are assigned
        val userRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${registeredUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val assignedRoleUids = userRoles.assignedRoles.map { it.uid }.toSet()
        assertTrue(assignedRoleUids.contains(createdRole1.uid)) {
            "User should have registration role 1. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
        assertTrue(assignedRoleUids.contains(createdRole2.uid)) {
            "User should have registration role 2. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
    }

    @Test
    fun testRegisterUserWithNonExistentRoleUids() {
        // Create account first
        val accountDto = AccountDto(
            accountName = "Test Account for Non-Existent Roles",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        // Create one valid role
        val validRoleDto = RoleDto(
            name = "Valid Role",
            accountUid = createdAccount.uid!!,
            disabled = false,
            description = "Valid role for test"
        )
        val createdValidRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", validRoleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        // Register user with mix of valid and non-existent role UIDs
        val nonExistentRoleUid1 = UUID.randomUUID()
        val nonExistentRoleUid2 = UUID.randomUUID()
        val registerUserDto = RegisterUserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.user.nonexistent@example.com",
            accountUid = createdAccount.uid,
            username = "testusernonexistent",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID(),
            roleUids = listOf(createdValidRole.uid!!, nonExistentRoleUid1, nonExistentRoleUid2)
        )

        // Registration should succeed even with non-existent roles
        val registeredUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(registeredUser)
        assertEquals(registerUserDto.email, registeredUser.email)

        // Check that only valid role is assigned (non-existent roles should be skipped)
        val userRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${registeredUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val assignedRoleUids = userRoles.assignedRoles.map { it.uid }.toSet()
        assertTrue(assignedRoleUids.contains(createdValidRole.uid)) {
            "User should have valid role. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
        assertFalse(assignedRoleUids.contains(nonExistentRoleUid1)) {
            "User should not have non-existent role 1"
        }
        assertFalse(assignedRoleUids.contains(nonExistentRoleUid2)) {
            "User should not have non-existent role 2"
        }
    }

    @Test
    fun testRegisterUserWithValidApiToken() {
        val registerUserDto = RegisterUserDto(
            firstName = "ApiToken",
            lastName = "User",
            email = "apitoken.user@example.com",
            accountUid = null,
            username = "apitokenuser",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val registeredUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(registeredUser)
        assertEquals(registerUserDto.email, registeredUser.email)
        assertEquals(registerUserDto.uid, registeredUser.uid)
        assertNotNull(registeredUser.accountUid)
    }

    @Test
    fun testRegisterUserWithNewSmileInspectorAccountCreatesBillingProfile() {
        val registerUserDto = RegisterUserDto(
            firstName = "Billing",
            lastName = "NewAccount",
            email = "billing.newaccount@example.com",
            accountUid = null,
            username = "billingnewaccount",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val registeredUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(registeredUser.accountUid)
        verifyBlocking(cloudApiClientMock) {
            createProfile(eq(registeredUser.accountUid!!), eq("Bearer test-api-token"))
        }
    }

    @Test
    fun testBillingProfileCreatedAfterAccountTransactionCommitted() {
        val accountVisibleDuringBillingCall = java.util.concurrent.atomic.AtomicReference<Boolean?>(null)

        wheneverBlocking { cloudApiClientMock.createProfile(any(), any()) }.doAnswer { invocation ->
            val accountUid = invocation.getArgument<UUID>(0)
            var visible = false
            val reader = Thread {
                visible = runBlocking { accountRepository.findByUid(accountUid) != null }
            }
            reader.start()
            reader.join()
            accountVisibleDuringBillingCall.set(visible)
            BillingProfileResponse(
                accountUid = accountUid,
                chargebeeCustomerId = null,
                currentPlanCode = "PAY_AS_YOU_GO",
                currentPlanStatus = BillingPlanStatus.BETA,
                accessStatus = AccessStatus.ACTIVE,
                currentBalance = BigDecimal.ZERO,
                canPerformBillableOperations = false,
            )
        }

        val registerUserDto = RegisterUserDto(
            firstName = "Race",
            lastName = "Condition",
            email = "race.condition@example.com",
            accountUid = null,
            username = "racecondition",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val registeredUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertNotNull(registeredUser.accountUid)
        assertEquals(
            true,
            accountVisibleDuringBillingCall.get(),
            "Account must be committed and visible to other connections before the billing profile is created"
        )
    }

    @Test
    fun testRegisterUserWithNewNonSmileInspectorAccountDoesNotCreateBillingProfile() {
        val registerUserDto = RegisterUserDto(
            firstName = "Billing",
            lastName = "MeshAccount",
            email = "billing.meshaccount@example.com",
            accountUid = null,
            username = "billingmeshaccount",
            appName = AppName.MESHINSPECTOR,
            uid = UUID.randomUUID()
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        verifyBlocking(cloudApiClientMock, never()) {
            createProfile(any(), any())
        }
    }

    @Test
    fun testRegisterUserIntoExistingAccountDoesNotCreateBillingProfile() {
        val registerUserDto = RegisterUserDto(
            firstName = "Billing",
            lastName = "ExistingAccount",
            email = "billing.existingaccount@example.com",
            accountUid = account.uid,
            username = "billingexistingaccount",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        verifyBlocking(cloudApiClientMock, never()) {
            createProfile(any(), any())
        }
    }

    @Test
    fun testRegisterUserWithInvalidApiTokenReturns401() {
        val registerUserDto = RegisterUserDto(
            firstName = "Invalid",
            lastName = "Token",
            email = "invalid.token@example.com",
            accountUid = null,
            username = "invalidtoken",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val ex = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer wrong-token"),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.status)
    }

    @Test
    fun testRegisterUserWithMissingAuthorizationHeaderFails() {
        val registerUserDto = RegisterUserDto(
            firstName = "No",
            lastName = "Auth",
            email = "no.auth@example.com",
            accountUid = null,
            username = "noauth",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val ex = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                    .header("Content-Type", "application/json"),
                Argument.of(String::class.java)
            )
        }
        assertTrue(ex.status.code >= 400) {
            "Request without Authorization header should fail. Status: ${ex.status}"
        }
    }

    @Test
    fun testRegisterUserWithMalformedAuthorizationHeaderReturns401() {
        val registerUserDto = RegisterUserDto(
            firstName = "Malformed",
            lastName = "Auth",
            email = "malformed.auth@example.com",
            accountUid = null,
            username = "malformedauth",
            appName = AppName.SMILEINSPECTOR,
            uid = UUID.randomUUID()
        )

        val ex = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.POST("/v1/users/actions/register", registerUserDto)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "test-api-token"),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.UNAUTHORIZED, ex.status)
    }

    @Test
    fun testGetUserByUidFromDifferentAccountShouldFail() {
        val account1OwnerDto = UserDto(
            firstName = "Account1",
            lastName = "Owner",
            email = "account1.owner.access@example.com",
            accountUid = null,
            username = "account1owner"
        )
        val account1Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account1OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account2OwnerDto = UserDto(
            firstName = "Account2",
            lastName = "Owner",
            email = "account2.owner.access@example.com",
            accountUid = null,
            username = "account2owner"
        )
        val account2Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account2OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account1AdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = account1Owner.uid!!.toString())

        // Account admin from account1 should NOT be able to access user from account2
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<UserDto>("/v1/users/${account2Owner.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(account1AdminJwt),
                UserDto::class.java
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status) {
            "Account admin should NOT have access to users from other accounts. Expected FORBIDDEN status."
        }
    }

    @Test
    fun testGetExistsByEmailWhenUserExists() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = createdUser.email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserExistsResponseDto::class.java
        )

        assertNotNull(response)
        assertTrue(response.exists) {
            "User with email ${createdUser.email} should exist"
        }
    }

    @Test
    fun testGetExistsByEmailWhenUserDoesNotExist() {
        val nonExistentEmail = "nonexistent.user@example.com"

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = nonExistentEmail))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserExistsResponseDto::class.java
        )

        assertNotNull(response)
        assertFalse(response.exists) {
            "User with email $nonExistentEmail should not exist"
        }
    }

    @Test
    fun testGetExistsByEmailWithAccountAdminPermission() {
        val userDtoForNewAccount = userDto.copy(accountUid = null)

        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDtoForNewAccount)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = createdUser.email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid.toString())),
            UserExistsResponseDto::class.java
        )

        assertNotNull(response)
        assertTrue(response.exists) {
            "User with email ${createdUser.email} should exist"
        }
    }

    @Test
    fun testGetExistsByEmailCaseInsensitive() {
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val upperCaseEmail = createdUser.email.uppercase()
        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = upperCaseEmail))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserExistsResponseDto::class.java
        )

        assertNotNull(response)
        assertTrue(response.exists) {
            "User should be found regardless of email case. Original: ${createdUser.email}, Searched: $upperCaseEmail"
        }
    }

    @Test
    fun testGetExistsByEmailWithSpecialCharacters() {
        val userWithSpecialEmail = UserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.user+special@example.com",
            accountUid = account.uid,
            username = "testuserspecial"
        )

        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userWithSpecialEmail)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = createdUser.email))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserExistsResponseDto::class.java
        )

        assertNotNull(response)
        assertTrue(response.exists) {
            "User with special characters in email should exist"
        }
    }

    @Test
    fun testRegisterUserDefaultsConsentAndMarketingOptInToFalse() {
        val uid = UUID.randomUUID()
        val registerDto = RegisterUserDto(
            firstName = "Consent",
            lastName = "Default",
            email = "consent.default@example.com",
            accountUid = null,
            username = "consentdefault",
            appName = AppName.SMILEINSPECTOR,
            uid = uid
        )

        val registered = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertFalse(registered.isConsentAccepted)
        assertFalse(registered.marketingEmailsOptIn)

        val stored = runBlocking { userRepository.findByUid(uid) }
        assertNotNull(stored)
        assertFalse(stored!!.isConsentAccepted)
        assertFalse(stored.marketingEmailsOptIn)
    }

    @Test
    fun testRegisterUserPersistsExplicitConsentAndMarketingOptIn() {
        val uid = UUID.randomUUID()
        val registerDto = RegisterUserDto(
            firstName = "Consent",
            lastName = "Explicit",
            email = "consent.explicit@example.com",
            accountUid = null,
            username = "consentexplicit",
            appName = AppName.SMILEINSPECTOR,
            uid = uid,
            isConsentAccepted = false,
            marketingEmailsOptIn = false
        )

        val registered = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/actions/register", registerDto)
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer test-api-token"),
            UserDto::class.java
        )

        assertFalse(registered.isConsentAccepted)
        assertFalse(registered.marketingEmailsOptIn)

        val stored = runBlocking { userRepository.findByUid(uid) }
        assertNotNull(stored)
        assertFalse(stored!!.isConsentAccepted)
        assertFalse(stored.marketingEmailsOptIn)
    }

    private fun createMeshInspectorUser(email: String, accountUid: UUID): UserDto = client.toBlocking().retrieve(
        HttpRequest.POST(
            "/v1/users/?appName=SMILEINSPECTOR",
            UserDto(firstName = "Staff", lastName = "Member", email = email, accountUid = accountUid, username = email)
        )
            .header("Content-Type", "application/json")
            .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
        UserDto::class.java
    )

    private fun moveUser(user: UserDto, accountUid: UUID) {
        client.toBlocking().retrieve(
            HttpRequest.PUT(
                "/v1/users/${user.uid}",
                UserDto(
                    firstName = user.firstName,
                    lastName = user.lastName,
                    email = user.email,
                    accountUid = accountUid,
                    disabled = user.disabled,
                    uid = user.uid,
                    username = user.username,
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
    }

    private fun roleNamesOf(user: UserDto): List<String> = client.toBlocking().retrieve(
        HttpRequest.GET<UserRolesDto>("/v1/users/${user.uid}/roles")
            .header("Accept", "application/json")
            .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
        UserRolesDto::class.java
    ).assignedRoles.map { it.name }

    @Test
    fun testMeshInspectorUserGetsNoRootAdminRoleOutsideMeshLib() {
        val created = createMeshInspectorUser("staff-outside@meshinspector.com", account.uid)

        assertFalse(roleNamesOf(created).contains(RoleName.ROOT_ADMIN))
    }

    @Test
    fun testMeshInspectorUserMovedOutOfMeshLibGetsNoRootAdminRole() {
        val created = createMeshInspectorUser("staff-moved-out@meshinspector.com", defaultAccount.uid)

        moveUser(created, account.uid)

        assertFalse(roleNamesOf(created).contains(RoleName.ROOT_ADMIN))
    }

    @Test
    fun testMeshInspectorUserMovedIntoMeshLibGetsRootAdminRole() {
        runBlocking {
            roleRepository.save(
                Role(uid = UUID.randomUUID(), name = RoleName.ROOT_ADMIN, accountId = defaultAccount.id, systemRole = true)
            )
        }
        val created = createMeshInspectorUser("staff-moved-in@meshinspector.com", account.uid)

        moveUser(created, defaultAccount.uid)

        assertTrue(roleNamesOf(created).contains(RoleName.ROOT_ADMIN))
    }

    @Test
    fun testCreateUserWithUnknownAppNameReturnsBadRequest() {
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.POST("/v1/users/?appName=UNKNOWN", userDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                UserDto::class.java
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    private fun registerUser(email: String, accountUid: UUID? = null): UserDto = client.toBlocking().retrieve(
        HttpRequest.POST(
            "/v1/users/actions/register",
            RegisterUserDto(
                firstName = "Test",
                lastName = "User",
                email = email,
                accountUid = accountUid,
                username = email,
                appName = AppName.SMILEINSPECTOR,
                uid = UUID.randomUUID(),
            )
        )
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer test-api-token"),
        UserDto::class.java
    )

    private fun moveUserToAccount(userUid: UUID, request: MoveUserToAccountDto, authHeader: String = "Bearer test-api-token") =
        client.toBlocking().exchange(
            HttpRequest.PUT("/v1/users/$userUid/account", request)
                .header("Content-Type", "application/json")
                .header("Authorization", authHeader),
            UserDto::class.java
        )

    @Test
    fun testMoveUserToAccountGivesInvitationRolesAndClearsOldOwner() {
        val target = registerUser("move.target@example.com")
        val invited = registerUser("move.invited@example.com")
        val role = runBlocking {
            val targetAccount = accountRepository.findByUid(target.accountUid!!)!!
            roleRepository.save(Role(uid = UUID.randomUUID(), name = "Invited Role", accountId = targetAccount.id, systemRole = false))
        }

        val response = moveUserToAccount(invited.uid!!, MoveUserToAccountDto(target.accountUid!!, listOf(role.uid)))

        assertEquals(HttpStatus.OK, response.status)
        assertEquals(target.accountUid, response.body()!!.accountUid)
        val roleNames = roleNamesOf(invited)
        assertTrue(roleNames.contains("Invited Role")) { "Roles: $roleNames" }
        assertFalse(roleNames.contains(RoleName.ACCOUNT_ADMIN)) { "Roles: $roleNames" }
        val oldAccount = runBlocking { accountRepository.findByUid(invited.accountUid!!) }
        assertNull(oldAccount!!.accountOwnerId)
    }

    @Test
    fun testMoveUserToSameAccountChangesNothing() {
        val user = registerUser("move.same@example.com")

        val response = moveUserToAccount(user.uid!!, MoveUserToAccountDto(user.accountUid!!))

        assertEquals(HttpStatus.OK, response.status)
        assertTrue(roleNamesOf(user).contains(RoleName.ACCOUNT_ADMIN))
    }

    @Test
    fun testMoveOwnerOfAccountWithOtherUsersReturnsBadRequest() {
        val owner = registerUser("move.busy.owner@example.com")
        registerUser("move.busy.member@example.com", owner.accountUid)
        val target = registerUser("move.busy.target@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            moveUserToAccount(owner.uid!!, MoveUserToAccountDto(target.accountUid!!))
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        val stored = runBlocking { userRepository.findByUid(owner.uid!!) }
        assertEquals(owner.accountUid, runBlocking { accountRepository.findById(stored!!.accountId) }!!.uid)
    }

    @Test
    fun testMoveUserToAccountWithWrongTokenReturnsUnauthorized() {
        val user = registerUser("move.unauthorized@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            moveUserToAccount(user.uid!!, MoveUserToAccountDto(account.uid), "Bearer wrong-token")
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }
}
