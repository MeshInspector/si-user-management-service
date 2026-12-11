package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.CurrentAccountUpdateDto
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.GroupsWithRolesListDto
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserRolesDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Permission
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RolePermission
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.time.OffsetDateTime
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class CurrentAccountControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    private lateinit var groupRepository: GroupRepository

    @Inject
    private lateinit var userRepository: UserRepository

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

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
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var defaultUser: User

    lateinit var adminRole: Role

    lateinit var accountAdminRole: Role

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

            defaultUser = userRepository.findById(DEFAULT_ACCOUNT_OWNER_ID)
                ?: throw IllegalStateException("Default user not found")

            val account = accountRepository.save(
                Account(
                    uid = UUID.randomUUID(),
                    accountName = "Test Account for Setup",
                    accountOwnerId = defaultUser.id,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)

            adminRole = Role(
                id = 1L,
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
                systemRole = true
            )
            roleRepository.save(accountAdminRole)
        }
    }

    @Test
    fun testGetCurrentAccountWithAccountAdminPermission() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.current.owner@example.com",
                accountUid = null,
                username = "accountcurrentowner"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<AccountDto>("/v1/accounts/current")
                .header("Accept", "application/json")
                .bearerAuth(ownerJwt),
            AccountDto::class.java
        )

        assertEquals(owner.accountUid, response.uid)
    }

    @Test
    fun testGetCurrentAccountWithRootAdminPermission() {
        val rootAdmin = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Root",
                lastName = "Admin",
                email = "root-admin@meshinspector.com",
                accountUid = null,
                username = "rootadmincurrentaccount"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdmin.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<AccountDto>("/v1/accounts/current")
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            AccountDto::class.java
        )

        assertEquals(rootAdmin.accountUid, response.uid)
    }

    @Test
    fun testGetCurrentAccountWithoutRequiredPermissions() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.current.owner.permission@example.com",
                accountUid = null,
                username = "accountcurrentownerpermission"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Regular",
                lastName = "User",
                email = "account.current.regular.permission@example.com",
                accountUid = owner.accountUid,
                username = "accountcurrentregularpermission"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<AccountDto>("/v1/accounts/current")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                AccountDto::class.java
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun testUpdateCurrentAccountWithAccountAdminPermission() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.update.owner@example.com",
                accountUid = null,
                username = "accountupdateowner"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/accounts/current", CurrentAccountUpdateDto(accountName = "Renamed Account"))
                .header("Content-Type", "application/json")
                .bearerAuth(ownerJwt),
            AccountDto::class.java
        )

        assertEquals(owner.accountUid, response.uid)
        assertEquals("Renamed Account", response.accountName)
    }

    @Test
    fun testUpdateCurrentAccountWithRootAdminPermission() {
        val rootAdmin = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Root",
                lastName = "Admin",
                email = "root-admin-update@meshinspector.com",
                accountUid = null,
                username = "rootadminupdateaccount"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdmin.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/accounts/current", CurrentAccountUpdateDto(accountName = "Root Renamed Account"))
                .header("Content-Type", "application/json")
                .bearerAuth(rootAdminJwt),
            AccountDto::class.java
        )

        assertEquals(rootAdmin.accountUid, response.uid)
        assertEquals("Root Renamed Account", response.accountName)
    }

    @Test
    fun testUpdateCurrentAccountWithBlankNameReturnsBadRequest() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.update.blank@example.com",
                accountUid = null,
                username = "accountupdateblank"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.PATCH("/v1/accounts/current", CurrentAccountUpdateDto(accountName = " "))
                    .header("Content-Type", "application/json")
                    .bearerAuth(ownerJwt),
                AccountDto::class.java
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testUpdateCurrentAccountWithoutRequiredPermissions() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.update.owner.permission@example.com",
                accountUid = null,
                username = "accountupdateownerpermission"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Regular",
                lastName = "User",
                email = "account.update.regular.permission@example.com",
                accountUid = owner.accountUid,
                username = "accountupdateregularpermission"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.PATCH("/v1/accounts/current", CurrentAccountUpdateDto(accountName = "Should Not Update"))
                    .header("Content-Type", "application/json")
                    .bearerAuth(regularUserJwt),
                AccountDto::class.java
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun testUpdateCurrentAccountOnlyUpdatesOwnAccount() {
        val user1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Update",
                lastName = "User1",
                email = "update.user1.isolation@example.com",
                accountUid = null,
                username = "updateuser1isolation"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val user2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Update",
                lastName = "User2",
                email = "update.user2.isolation@example.com",
                accountUid = null,
                username = "updateuser2isolation"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val user1Jwt = userGeneratorForSecurityPass.generateTestJwt(sub = user1.uid!!.toString())
        val user2Jwt = userGeneratorForSecurityPass.generateTestJwt(sub = user2.uid!!.toString())

        client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/accounts/current", CurrentAccountUpdateDto(accountName = "User1 Renamed"))
                .header("Content-Type", "application/json")
                .bearerAuth(user1Jwt),
            AccountDto::class.java
        )

        val user2Account = client.toBlocking().retrieve(
            HttpRequest.GET<AccountDto>("/v1/accounts/current")
                .header("Accept", "application/json")
                .bearerAuth(user2Jwt),
            AccountDto::class.java
        )

        assertEquals(user2.accountUid, user2Account.uid)
        assertNotEquals("User1 Renamed", user2Account.accountName)
    }

    @Test
    fun testGetCurrentAccountRoles() {
        val userDto = UserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.current.roles@example.com",
            accountUid = null,
            username = "testcurrentroles"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Test Role 1",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "First test role"
        )
        val roleDto2 = RoleDto(
            name = "Test Role 2",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Second test role"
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

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles")
                .header("Accept", "application/json")
                .bearerAuth(userJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty())

        val roleNames = items.map { it.name }.toSet()
        assertTrue(roleNames.contains(createdRole1.name)) {
            "Response should contain created role 1. Roles: $roleNames"
        }
        assertTrue(roleNames.contains(createdRole2.name)) {
            "Response should contain created role 2. Roles: $roleNames"
        }

        items.forEach { role ->
            assertEquals(createdUser.accountUid, role.accountUid) {
                "Role ${role.name} should belong to user's account ${createdUser.accountUid}, but belongs to ${role.accountUid}"
            }
        }
    }

    @Test
    fun testGetCurrentAccountRolesWithPagination() {
        val userDto = UserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.pagination@example.com",
            accountUid = null,
            username = "testpagination"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        for (i in 1..5) {
            val roleDto = RoleDto(
                name = "Pagination Role $i",
                accountUid = createdUser.accountUid!!,
                disabled = false,
                description = "Role for pagination test $i"
            )
            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/roles/", roleDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                RoleDto::class.java
            )
        }

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        var response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles?page=0&size=2")
                .header("Accept", "application/json")
                .bearerAuth(userJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        var items = response.items as List<RoleExtendedDto>
        assertEquals(2, items.size)
        assertEquals(0, response.page)
        assertEquals(2, response.pageSize)
        assertTrue(response.totalCount >= 5)

        response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles?page=1&size=2")
                .header("Accept", "application/json")
                .bearerAuth(userJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        items = response.items as List<RoleExtendedDto>
        assertEquals(2, items.size)
        assertEquals(1, response.page)
        assertEquals(2, response.pageSize)
    }

    @Test
    fun testGetCurrentAccountRolesSortingByCreationDesc() {
        val userDto = UserDto(
            firstName = "Sort",
            lastName = "Roles",
            email = "sort.roles@example.com",
            accountUid = null,
            username = "sortroles"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val oldRole = RoleDto(
            name = "Sort Role Old",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Old role"
        )
        val middleRole = RoleDto(
            name = "Sort Role Middle",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Middle role"
        )
        val newRole = RoleDto(
            name = "Sort Role New",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "New role"
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", oldRole)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", middleRole)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", newRole)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())
        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles?sort=createdWhen,desc")
                .header("Accept", "application/json")
                .bearerAuth(userJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        val roleNames = items.map { it.name }
        val filteredRoles = roleNames.filter { it in listOf(oldRole.name, middleRole.name, newRole.name) }

        assertEquals(
            listOf(newRole.name, middleRole.name, oldRole.name),
            filteredRoles
        )
    }

    @Test
    fun testGetCurrentAccountRolesWithSearchTerm() {
        val userDto = UserDto(
            firstName = "Test",
            lastName = "User",
            email = "test.search@example.com",
            accountUid = null,
            username = "testsearch"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Admin Role",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Admin role"
        )
        val roleDto2 = RoleDto(
            name = "User Role",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "User role"
        )
        val roleDto3 = RoleDto(
            name = "Manager Role",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Manager role"
        )

        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto3)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val userJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles?searchTerm=Admin")
                .header("Accept", "application/json")
                .bearerAuth(userJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty())
        assertTrue(items.any { it.name.contains("Admin", ignoreCase = true) }) {
            "Response should contain role with 'Admin' in name. Roles: ${items.map { it.name }}"
        }

        val adminRole = items.find { it.name.contains("Admin Role", ignoreCase = true) }
        assertNotNull(adminRole)
        assertEquals(createdUser.accountUid, adminRole?.accountUid)
        assertEquals(createdRole1.uid, adminRole?.uid)
    }

    @Test
    fun testGetCurrentAccountRolesOnlyReturnsUserAccountRoles() {
        val userDto1 = UserDto(
            firstName = "User",
            lastName = "One",
            email = "user1.isolation@example.com",
            accountUid = null,
            username = "user1isolation"
        )
        val user1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userDto2 = UserDto(
            firstName = "User",
            lastName = "Two",
            email = "user2.isolation@example.com",
            accountUid = null,
            username = "user2isolation"
        )
        val user2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "User1 Role",
            accountUid = user1.accountUid!!,
            disabled = false,
            description = "Role for user1 account"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val roleDto2 = RoleDto(
            name = "User2 Role",
            accountUid = user2.accountUid!!,
            disabled = false,
            description = "Role for user2 account"
        )
        val createdRole2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val user1Jwt = userGeneratorForSecurityPass.generateTestJwt(sub = user1.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles")
                .header("Accept", "application/json")
                .bearerAuth(user1Jwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>

        items.forEach { role ->
            assertEquals(user1.accountUid, role.accountUid) {
                "Role ${role.name} should belong to user1's account ${user1.accountUid}, but belongs to ${role.accountUid}"
            }
        }

        assertTrue(items.any { it.uid == createdRole1.uid }) {
            "User1 should see their account's role. Roles: ${items.map { it.name }}"
        }

        assertFalse(items.any { it.uid == createdRole2.uid }) {
            "User1 should NOT see user2's account role. Roles: ${items.map { it.name }}"
        }
    }

    @Test
    fun testGetCurrentAccountRolesWithAccountAdminPermission() {
        val userDto = UserDto(
            firstName = "Account",
            lastName = "Admin",
            email = "account.admin@example.com",
            accountUid = null,
            username = "accountadmin"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Test Role for Account Admin",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Role for account admin test"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty())

        assertTrue(items.any { it.uid == createdRole1.uid }) {
            "Account admin should see roles from their account. Roles: ${items.map { it.name }}"
        }

        items.forEach { role ->
            assertEquals(createdUser.accountUid, role.accountUid) {
                "Role ${role.name} should belong to account admin's account ${createdUser.accountUid}, but belongs to ${role.accountUid}"
            }
        }
    }

    @Test
    fun testGetCurrentAccountRolesWithRootAdminPermission() {
        val userDto = UserDto(
            firstName = "Root",
            lastName = "Admin",
            email = "root-admin@meshinspector.com", // @meshinspector.com gets ROOT_ADMIN automatically
            accountUid = null,
            username = "rootadmin"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Test Role for Root Admin",
            accountUid = createdUser.accountUid!!,
            disabled = false,
            description = "Role for root admin test"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = createdUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles")
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty())

        assertTrue(items.any { it.uid == createdRole1.uid }) {
            "Root admin should see roles from their account. Roles: ${items.map { it.name }}"
        }

        items.forEach { role ->
            assertEquals(createdUser.accountUid, role.accountUid) {
                "Role ${role.name} should belong to root admin's account ${createdUser.accountUid}, but belongs to ${role.accountUid}"
            }
        }
    }

    @Test
    fun testGetCurrentAccountRolesWithoutRequiredPermissions() {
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

        val regularUserDto = UserDto(
            firstName = "Regular",
            lastName = "User",
            email = "regular.user@example.com",
            accountUid = firstUser.accountUid,
            username = "regularuser"
        )
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", regularUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${regularUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertFalse(regularUserRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "Regular user should NOT have ACCOUNT_ADMIN role. Assigned roles: ${regularUserRoles.assignedRoles.map { it.name }}"
        }
        assertFalse(regularUserRoles.assignedRoles.any { it.name == RoleName.ROOT_ADMIN }) {
            "Regular user should NOT have ROOT_ADMIN role. Assigned roles: ${regularUserRoles.assignedRoles.map { it.name }}"
        }

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/current/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                Argument.of(
                    PaginatedResponse::class.java,
                    RoleExtendedDto::class.java
                )
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status) {
            "Regular user without ACCOUNT_ADMIN or ROOT_ADMIN should get UNAUTHORIZED status"
        }
    }

    @Test
    fun testGetCurrentAccountGroups() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Group",
                lastName = "Owner",
                email = "group.owner@example.com",
                accountUid = null,
                username = "groupowner"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val groupDto = GroupDto(
            name = "Account Group",
            accountUid = owner.accountUid!!,
            disabled = false
        )
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<GroupsWithRolesListDto>("/v1/accounts/current/groups")
                .header("Accept", "application/json")
                .bearerAuth(ownerJwt),
            GroupsWithRolesListDto::class.java
        )

        val groups = response.groups
        assertTrue(groups.any { it.uid == createdGroup.uid.toString() }) {
            "Expected group to be returned for current account"
        }
    }

    @Test
    fun testGetCurrentAccountGroupsOnlyReturnsOwnAccount() {
        val user1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Group",
                lastName = "User1",
                email = "group.user1@example.com",
                accountUid = null,
                username = "groupuser1"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val user2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Group",
                lastName = "User2",
                email = "group.user2@example.com",
                accountUid = null,
                username = "groupuser2"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val group1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", GroupDto(
                name = "User1 Group",
                accountUid = user1.accountUid!!,
                disabled = false
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )
        val group2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", GroupDto(
                name = "User2 Group",
                accountUid = user2.accountUid!!,
                disabled = false
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val user1Jwt = userGeneratorForSecurityPass.generateTestJwt(sub = user1.uid!!.toString())
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<GroupsWithRolesListDto>("/v1/accounts/current/groups")
                .header("Accept", "application/json")
                .bearerAuth(user1Jwt),
            GroupsWithRolesListDto::class.java
        )

        val groupUids = response.groups.map { it.uid }.toSet()
        assertTrue(groupUids.contains(group1.uid.toString()))
        assertFalse(groupUids.contains(group2.uid.toString()))
    }

    @Test
    fun testGetCurrentAccountGroupsWithoutRequiredPermissions() {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Group",
                lastName = "Owner",
                email = "group.owner.permission@example.com",
                accountUid = null,
                username = "groupownerpermission"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Group",
                lastName = "Regular",
                email = "group.regular@example.com",
                accountUid = owner.accountUid,
                username = "groupregular"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<GroupsWithRolesListDto>("/v1/accounts/current/groups")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                GroupsWithRolesListDto::class.java
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun testGetCurrentAccountUsers() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Account",
                lastName = "Owner",
                email = "account.owner.users@example.com",
                accountUid = null,
                username = "accountownerusers"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val sameAccountUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Same",
                lastName = "Account",
                email = "same.account@example.com",
                accountUid = accountOwner.accountUid,
                username = "sameaccount"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val otherAccountUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Other",
                lastName = "Account",
                email = "other.account@example.com",
                accountUid = null,
                username = "otheraccount"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>
        val returnedEmails = items.map { it.email }.toSet()

        assertTrue(returnedEmails.contains(accountOwner.email))
        assertTrue(returnedEmails.contains(sameAccountUser.email))
        assertFalse(returnedEmails.contains(otherAccountUser.email))
    }

    @Test
    fun testGetCurrentAccountUsersIncludesCreatedAt() {
        val before = OffsetDateTime.now().minusMinutes(1)

        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "CreatedAt",
                lastName = "Owner",
                email = "createdat.owner@example.com",
                accountUid = null,
                username = "createdatowner"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>
        val ownerItem = items.find { it.email == accountOwner.email }
        assertNotNull(ownerItem)
        assertTrue(ownerItem!!.createdAt.isAfter(before)) {
            "createdAt should be populated and recent, but was ${ownerItem.createdAt}"
        }
    }

    @Test
    fun testGetCurrentAccountUsersWithPagination() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Owner",
                lastName = "Paging",
                email = "owner.paging@example.com",
                accountUid = null,
                username = "ownerpaging"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        for (i in 1..5) {
            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                    firstName = "Paging$i",
                    lastName = "User$i",
                    email = "paging.user$i@example.com",
                    accountUid = accountOwner.accountUid,
                    username = "paginguser$i"
                ))
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                UserDto::class.java
            )
        }

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users?page=0&size=2")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>
        assertEquals(2, items.size)
        assertEquals(0, response.page)
        assertEquals(2, response.pageSize)
        assertTrue(response.totalCount >= 6)
    }

    @Test
    fun testGetCurrentAccountUsersSortingByCreationDesc() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Owner",
                lastName = "Sorting",
                email = "owner.sorting@example.com",
                accountUid = null,
                username = "ownersorting"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val oldUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Old",
                lastName = "User",
                email = "sort.old@example.com",
                accountUid = accountOwner.accountUid,
                username = "sortold"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val middleUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Middle",
                lastName = "User",
                email = "sort.middle@example.com",
                accountUid = accountOwner.accountUid,
                username = "sortmiddle"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val newUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "New",
                lastName = "User",
                email = "sort.new@example.com",
                accountUid = accountOwner.accountUid,
                username = "sortnew"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users?size=50&sort=createdWhen,desc")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>
        val emails = items.map { it.email }
        val filteredEmails = emails.filter {
            it in listOf(oldUser.email, middleUser.email, newUser.email)
        }

        assertEquals(
            listOf(newUser.email, middleUser.email, oldUser.email),
            filteredEmails
        )
    }

    @Test
    fun testGetCurrentAccountUsersWithSearchTerm() {
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Owner",
                lastName = "Search",
                email = "owner.search@example.com",
                accountUid = null,
                username = "ownersearch"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Search",
                lastName = "Match",
                email = "search.match@example.com",
                accountUid = accountOwner.accountUid,
                username = "searchmatch"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Another",
                lastName = "User",
                email = "another.user@example.com",
                accountUid = accountOwner.accountUid,
                username = "anotheruser"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())
        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users?searchTerm=Search")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>
        assertTrue(items.any { it.email == "search.match@example.com" }) {
            "Response should contain user with matching search term. Users: ${items.map { it.email }}"
        }
    }

    @Test
    fun testGetCurrentAccountUsersWithoutRequiredPermissions() {
        val firstUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "First",
                lastName = "User",
                email = "first.user.current.users@example.com",
                accountUid = null,
                username = "firstusercurrentusers"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", UserDto(
                firstName = "Regular",
                lastName = "User",
                email = "regular.user.current.users@example.com",
                accountUid = firstUser.accountUid,
                username = "regularusercurrentusers"
            ))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/current/users")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                Argument.of(
                    PaginatedResponse::class.java,
                    UsersListItemDto::class.java
                )
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun testGetCurrentAccountUsersByPermissionIncludeFilter() {
        val owner = createUser("byperm.include.owner@example.com", "bypermincludeowner", null)
        val member = createUser("byperm.include.member@example.com", "bypermincludemember", owner.accountUid)
        val otherAccountUser = createUser("byperm.include.other@example.com", "bypermincludeother", null)

        val permissionCode = "byperm_include_${UUID.randomUUID()}"
        runBlocking { assignPermissionToUser(owner.uid!!, permissionCode) }

        // a regular authenticated user (no admin permissions) is allowed to call this endpoint
        val memberJwt = userGeneratorForSecurityPass.generateTestJwt(sub = member.uid!!.toString())
        val argument = Argument.of(PaginatedResponse::class.java, UserDto::class.java)

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UserDto>>(
                "/v1/accounts/current/users/by-permission?includePermission=$permissionCode"
            )
                .header("Accept", "application/json")
                .bearerAuth(memberJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val emails = (response.items as List<UserDto>).map { it.email }.toSet()
        assertTrue(emails.contains(owner.email)) {
            "Owner has the permission and should be included. Emails: $emails"
        }
        assertFalse(emails.contains(member.email)) {
            "Member lacks the permission and should be excluded. Emails: $emails"
        }
        assertFalse(emails.contains(otherAccountUser.email)) {
            "User from another account must never appear. Emails: $emails"
        }
    }

    @Test
    fun testGetCurrentAccountUsersByPermissionExcludeFilter() {
        val owner = createUser("byperm.exclude.owner@example.com", "bypermexcludeowner", null)
        val member = createUser("byperm.exclude.member@example.com", "bypermexcludemember", owner.accountUid)

        val permissionCode = "byperm_exclude_${UUID.randomUUID()}"
        runBlocking { assignPermissionToUser(owner.uid!!, permissionCode) }

        val ownerJwt = userGeneratorForSecurityPass.generateTestJwt(sub = owner.uid!!.toString())
        val argument = Argument.of(PaginatedResponse::class.java, UserDto::class.java)

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UserDto>>(
                "/v1/accounts/current/users/by-permission?excludePermission=$permissionCode"
            )
                .header("Accept", "application/json")
                .bearerAuth(ownerJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val emails = (response.items as List<UserDto>).map { it.email }.toSet()
        assertFalse(emails.contains(owner.email)) {
            "Owner has the permission and should be excluded. Emails: $emails"
        }
        assertTrue(emails.contains(member.email)) {
            "Member lacks the permission and should be included. Emails: $emails"
        }
    }

    @Test
    fun testGetCurrentAccountUsersByPermissionRequiresAuthentication() {
        val argument = Argument.of(PaginatedResponse::class.java, UserDto::class.java)
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<UserDto>>("/v1/accounts/current/users/by-permission")
                    .header("Accept", "application/json"),
                argument
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    private fun createUser(email: String, username: String, accountUid: UUID?): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "ByPerm",
                    lastName = "User",
                    email = email,
                    accountUid = accountUid,
                    username = username
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

    private suspend fun assignPermissionToUser(userUid: UUID, permissionCode: String) {
        val user = userRepository.findByUid(userUid)
            ?: throw IllegalStateException("User $userUid not found")
        val account = accountRepository.findById(user.accountId)
            ?: throw IllegalStateException("Account ${user.accountId} not found")

        val permission = permissionRepository.save(
            Permission(
                uid = UUID.randomUUID(),
                name = "Display name for $permissionCode",
                code = permissionCode,
                description = "Permission for by-permission test",
                disabled = false,
                systemPermission = false
            )
        )
        val role = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Role for $permissionCode",
                accountId = account.id,
                disabled = false,
                description = "Role for by-permission test",
                systemRole = false
            )
        )
        rolePermissionRepository.save(RolePermission(roleId = role.id, permissionId = permission.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role.id))
    }
}
