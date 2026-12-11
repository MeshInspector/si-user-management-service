package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountStatusUpdateDto
import com.adalisk.services.dto.AccountUidsRequestDto
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.AccountsWithOwnerListResponse
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserRolesDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_ID
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.service.RoleService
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
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class AccountControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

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

    @Inject
    lateinit var roleService: RoleService

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    lateinit var accountDto: AccountDto

    lateinit var defaultUser: User

    lateinit var adminRole: Role

    lateinit var accountAdminRole: Role

    private fun meshLibWithRootAdminRole(): Account = runBlocking {
        val template = roleTemplateRepository.findByRoleNameAndSystemRole(RoleName.ROOT_ADMIN, true)!!
        roleService.createFromTemplateUidForAccount(template.uid, DEFAULT_ACCOUNT_ID)
        accountBillingStateRepository.save(
            AccountBillingState(
                accountId = DEFAULT_ACCOUNT_ID,
                planCode = BillingPlan.PlanCode.PAY_AS_YOU_GO,
                planName = BillingPlan.PlanName.PAY_AS_YOU_GO,
                billingPlanStatus = BillingPlanStatus.ACTIVE,
                accessStatus = AccessStatus.ACTIVE,
            )
        )
        accountRepository.findById(DEFAULT_ACCOUNT_ID)!!
    }

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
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

            accountDto = AccountDto(
                accountName = "Test Account",
                disabled = false,
                appName = AppName.SMILEINSPECTOR
            )
        }
    }

    @Test
    fun testGetAccountsList() {
        val accountDto1 = AccountDto(
            accountName = "Test Account 1",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )

        val accountDto2 = AccountDto(
            accountName = "Test Account 2",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )

        val createdAccount1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        val createdAccount2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val argument = Argument.of(
            PaginatedResponse::class.java,
            AccountWithOwnerDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<AccountWithOwnerDto>>("/v1/accounts/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        assertNotNull(resp)
        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<AccountWithOwnerDto>
        assertEquals(4, items.size)

        val createdNames = setOf(createdAccount1.accountName, createdAccount2.accountName)
        val retrievedNames = items.map { it.accountName }.toSet()

        assertTrue(retrievedNames.containsAll(createdNames)) {
            "Retrieved accounts do not contain all created accounts. Created: $createdNames, Retrieved: $retrievedNames"
        }
    }

    @Test
    fun testCreateAccount() {

        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        assertNotNull(createdAccount)
        assertEquals(accountDto.accountName, createdAccount.accountName)
        assertEquals(accountDto.disabled, createdAccount.disabled)
        assertNotNull(createdAccount.uid)
        assertEquals(UUID.fromString("00000000-0000-0000-0000-0000000000ad"), createdAccount.ownerUid)
    }

    @Test
    fun testGetAccountByUid() {
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val retrievedAccount = client.toBlocking().retrieve(
            HttpRequest.GET<AccountDto>("/v1/accounts/${createdAccount.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        assertNotNull(retrievedAccount)
        assertEquals(createdAccount.uid, retrievedAccount.uid)
        assertEquals(createdAccount.accountName, retrievedAccount.accountName)
        assertEquals(createdAccount.disabled, retrievedAccount.disabled)
        assertEquals(createdAccount.ownerUid, retrievedAccount.ownerUid)
    }

    @Test
    fun testGetAccountsByUids() {
        val accountDto1 = AccountDto(
            accountName = "Test Account ByUids 1",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )
        val accountDto2 = AccountDto(
            accountName = "Test Account ByUids 2",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )
        val accountDto3 = AccountDto(
            accountName = "Test Account ByUids 3",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )

        val createdAccount1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        val createdAccount3 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto3)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val requestDto = AccountUidsRequestDto(
            uids = listOf(createdAccount1.uid!!, createdAccount3.uid!!)
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/by-uids", requestDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            Argument.of(AccountsWithOwnerListResponse::class.java)
        )

        assertNotNull(response)
        assertEquals(2, response.items.size)

        val returnedUids = response.items.map { it.uid }.toSet()
        val expectedUids = setOf(createdAccount1.uid.toString(), createdAccount3.uid.toString())
        assertEquals(expectedUids, returnedUids)

        val acc1 = response.items.find { it.uid == createdAccount1.uid.toString() }
        assertNotNull(acc1)
        assertEquals(createdAccount1.accountName, acc1?.accountName)
        assertEquals(createdAccount1.disabled, acc1?.disabled)

        val acc3 = response.items.find { it.uid == createdAccount3.uid.toString() }
        assertNotNull(acc3)
        assertEquals(createdAccount3.accountName, acc3?.accountName)
        assertEquals(createdAccount3.disabled, acc3?.disabled)
    }

    @Test
    fun testGetAccountsByUidsEmptyList() {
        val requestDto = AccountUidsRequestDto(uids = emptyList())

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/accounts/by-uids", requestDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(AccountsWithOwnerListResponse::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun testGetAccountsByUidsNonExistent() {
        val nonExistentUid1 = UUID.randomUUID()
        val nonExistentUid2 = UUID.randomUUID()
        val requestDto = AccountUidsRequestDto(
            uids = listOf(nonExistentUid1, nonExistentUid2)
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/by-uids", requestDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            Argument.of(AccountsWithOwnerListResponse::class.java)
        )

        assertNotNull(response)
        assertEquals(0, response.items.size)
    }

    @Test
    fun testUpdateAccount() {

        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val updatedAccountDto = AccountDto(
            accountName = "Updated Test Account",
            disabled = false,
            uid = createdAccount.uid,
            appName = AppName.SMILEINSPECTOR
        )

        val updatedAccount = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/accounts/${createdAccount.uid}", updatedAccountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        assertNotNull(updatedAccount)
        assertEquals(createdAccount.uid, updatedAccount.uid)
        assertEquals(updatedAccountDto.accountName, updatedAccount.accountName)
        assertEquals(updatedAccountDto.disabled, updatedAccount.disabled)
    }

    @Test
    fun testDisableAccount() {
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val statusUpdateDto = AccountStatusUpdateDto(enabled = false)
        val disabledAccount = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/accounts/${createdAccount.uid}", statusUpdateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        assertNotNull(disabledAccount)
        assertEquals(createdAccount.uid, disabledAccount.uid)
        assertEquals(createdAccount.accountName, disabledAccount.accountName)
        assertTrue(disabledAccount.disabled)
    }

    @Test
    fun testDeleteAccount() {
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", accountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/accounts/${createdAccount.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<AccountDto>("/v1/accounts/${createdAccount.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                AccountDto::class.java
            )
        }
    }

    @Test
    fun testSystemAccountOperations() {
        // Create a system account directly in the database
        val systemAccount = runBlocking {
            accountRepository.save(
                Account(
                    uid = java.util.UUID.randomUUID(),
                    accountName = "System Account",
                    accountOwnerId = defaultUser.id,
                    disabled = false,
                    systemAccount = true,
                    appName = AppName.SMILEINSPECTOR
                )
            )
        }

        // Try to update the system account
        val updatedAccountDto = AccountDto(
            accountName = "Updated System Account",
            disabled = false,
            uid = systemAccount.uid,
            ownerUid = defaultUser.uid,
            appName = AppName.SMILEINSPECTOR
        )
        var exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PUT("/v1/accounts/${systemAccount.uid}", updatedAccountDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        var errorBody = exception.response.getBody(String::class.java).orElse(null)

        assertTrue(errorBody.contains("Cannot update system account"))

        // Try to disable the system account
        val statusUpdateDto = AccountStatusUpdateDto(enabled = false)
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/accounts/${systemAccount.uid}", statusUpdateDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot change status of system account"))

        // Try to delete the system account
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE("/v1/accounts/${systemAccount.uid}", "")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot delete system account"))

        // Verify that the system account still exists in the database
        val retrievedAccount = runBlocking {
            accountRepository.findByUid(systemAccount.uid)
        }
        assertNotNull(retrievedAccount)
        assertEquals(systemAccount.uid, retrievedAccount?.uid)
        assertEquals(systemAccount.accountName, retrievedAccount?.accountName)
        assertEquals(systemAccount.systemAccount, retrievedAccount?.systemAccount)
        assertTrue(retrievedAccount?.systemAccount == true)
    }

    @Test
    fun testUserCreationAndRoleAssignmentWithinAccount() {
        val firstUserDto = UserDto(
            firstName = "Owner",
            lastName = "User",
            email = "owner@meshinspector.com",
            accountUid = null,
            username = "owneruser"
        )
        val createdOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", firstUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val ownerRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdOwner.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertFalse(ownerRoles.assignedRoles.any { it.name == RoleName.ROOT_ADMIN })
        // First user in a new account should get Account Admin role
        assertTrue(ownerRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "First user should have ACCOUNT_ADMIN role. Assigned roles: ${ownerRoles.assignedRoles.map { it.name }}"
        }

        val secondUserDto = UserDto(
            firstName = "Member",
            lastName = "User",
            email = "member@meshinspector.com",
            accountUid = createdOwner.accountUid,
            username = "memberuser"
        )
        val createdMember = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", secondUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val memberRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdMember.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertFalse(memberRoles.assignedRoles.any { it.name == RoleName.TECHNICIAN }) {
            "Non-owner member should NOT have Technician. Assigned roles: ${memberRoles.assignedRoles.map { it.name }}"
        }
        // Second user should NOT get Account Admin role
        assertFalse(memberRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "Second user should NOT have ACCOUNT_ADMIN role. Assigned roles: ${memberRoles.assignedRoles.map { it.name }}"
        }
    }

    @Test
    fun testUserInExplicitEmptyAccountHasNoDefaultOrAdminRoles() {
        val emptyAccountDto = AccountDto(
            accountName = "Empty Account",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )
        val createdAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", emptyAccountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )

        val userDto = UserDto(
            firstName = "NoRole",
            lastName = "User",
            email = "norole.user@example.com",
            accountUid = createdAccount.uid,
            username = "noroleuser"
        )
        val createdUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", userDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val userRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${createdUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        assertEquals(0, userRoles.assignedRoles.size)
        assertFalse(userRoles.assignedRoles.any { it.name == RoleName.ROOT_ADMIN })
        assertFalse(userRoles.assignedRoles.any { it.name == RoleName.TECHNICIAN })
        // Account already has owner (defaultUser), so first user in this account should NOT get Account Admin role
        assertFalse(userRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "User in account with existing owner should NOT have ACCOUNT_ADMIN role. Assigned roles: ${userRoles.assignedRoles.map { it.name }}"
        }
    }

    @Test
    fun testSearchAccountsByAppName() {
        val meshAccountDto = AccountDto(
            accountName = "Mesh Account",
            disabled = false,
            appName = AppName.MESHINSPECTOR
        )
        val smileAccountDto = AccountDto(
            accountName = "Smile Account",
            disabled = false,
            appName = AppName.SMILEINSPECTOR
        )

        val mesh = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", meshAccountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        val smile = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", smileAccountDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        val argument = Argument.of(
            PaginatedResponse::class.java,
            AccountWithOwnerDto::class.java
        )
        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<AccountWithOwnerDto>>("/v1/accounts/?appName=SMILEINSPECTOR")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        assertNotNull(resp)
        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<AccountWithOwnerDto>
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.appName == AppName.SMILEINSPECTOR })
        assertTrue(items.any { it.accountName == smile.accountName })
        assertFalse(items.any { it.accountName == mesh.accountName })
    }

    @Test
    fun testSearchAccountsByOwnerEmail() {
        val owner1 = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Owner1",
                    lastName = "User",
                    email = "owner1.search@example.com",
                    accountUid = null,
                    username = "owner1user"
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )
        val owner2 = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=SMILEINSPECTOR",
                UserDto(
                    firstName = "Owner2",
                    lastName = "User",
                    email = "owner2.search@example.com",
                    accountUid = null,
                    username = "owner2user"
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val accountForOwner1 = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/accounts/",
                AccountDto(
                    accountName = "Account Owned By Owner1",
                    ownerUid = owner1.uid,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        assertEquals(owner1.uid, accountForOwner1.ownerUid)
        
        val accountForOwner2 = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/accounts/",
                AccountDto(
                    accountName = "Account Owned By Owner2",
                    ownerUid = owner2.uid,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            AccountDto::class.java
        )
        assertEquals(owner2.uid, accountForOwner2.ownerUid)

        val argument = Argument.of(
            PaginatedResponse::class.java,
            AccountWithOwnerDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<AccountWithOwnerDto>>("/v1/accounts/?searchTerm=" + owner1.email)
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<AccountWithOwnerDto>
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.ownerEmail == owner1.email })
        assertTrue(items.any { it.accountName == accountForOwner1.accountName })
        assertFalse(items.any { it.accountName == accountForOwner2.accountName })
    }

    @Test
    fun testFirstUserInNewAccountGetsAccountAdminRole() {
        val ownerDto = UserDto(
            firstName = "Owner",
            lastName = "User",
            email = "owner.newaccount@example.com",
            accountUid = null,
            username = "ownernewaccount"
        )
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", ownerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val ownerRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${owner.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )

        val roleNames = ownerRoles.assignedRoles.map { it.name }.toSet()
        assertTrue(roleNames.contains(RoleName.ACCOUNT_ADMIN)) {
            "Owner of a new account should have ACCOUNT_ADMIN. Roles: $roleNames"
        }
        assertTrue(roleNames.contains(RoleName.ACCOUNT_OWNER)) {
            "Owner of a new account should have ACCOUNT_OWNER. Roles: $roleNames"
        }
        assertTrue(roleNames.contains(RoleName.TECHNICIAN)) {
            "Technician is a default role, so owner should have it. Roles: $roleNames"
        }
    }

    @Test
    fun testGetAccountRolesByUidWithRootAdminPermission() {
        val account1UserDto = UserDto(
            firstName = "Account1",
            lastName = "User",
            email = "account1.user@example.com",
            accountUid = null,
            username = "account1user"
        )
        val account1User = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account1UserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account2UserDto = UserDto(
            firstName = "Account2",
            lastName = "User",
            email = "account2.user@example.com",
            accountUid = null,
            username = "account2user"
        )
        val account2User = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account2UserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val roleDto1 = RoleDto(
            name = "Account1 Role",
            accountUid = account1User.accountUid!!,
            disabled = false,
            description = "Role for account1"
        )
        val createdRole1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val roleDto2 = RoleDto(
            name = "Account2 Role",
            accountUid = account2User.accountUid!!,
            disabled = false,
            description = "Role for account2"
        )
        val createdRole2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val rootAdminUserDto = UserDto(
            firstName = "Root",
            lastName = "Admin",
            email = "root-admin@meshinspector.com",
            accountUid = meshLibWithRootAdminRole().uid,
            username = "rootadmin"
        )
        val rootAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", rootAdminUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Verify that root admin user has ROOT_ADMIN role
        val rootAdminRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${rootAdminUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertTrue(rootAdminRoles.assignedRoles.any { it.name == RoleName.ROOT_ADMIN }) {
            "Root admin user should have ROOT_ADMIN role. Assigned roles: ${rootAdminRoles.assignedRoles.map { it.name }}"
        }

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdminUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        // Root admin can get roles for account1
        val response1 = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${account1User.accountUid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items1 = response1.items as List<RoleExtendedDto>

        assertTrue(items1.any { it.uid == createdRole1.uid }) {
            "Root admin should see account1's role. Roles: ${items1.map { it.name }}"
        }

        assertFalse(items1.any { it.uid == createdRole2.uid }) {
            "Root admin should NOT see account2's role when querying account1. Roles: ${items1.map { it.name }}"
        }

        items1.forEach { role ->
            assertEquals(account1User.accountUid, role.accountUid) {
                "Role ${role.name} should belong to account1 ${account1User.accountUid}, but belongs to ${role.accountUid}"
            }
        }

        // Root admin can get roles for account2
        val response2 = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${account2User.accountUid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items2 = response2.items as List<RoleExtendedDto>

        assertTrue(items2.any { it.uid == createdRole2.uid }) {
            "Root admin should see account2's role. Roles: ${items2.map { it.name }}"
        }

        assertFalse(items2.any { it.uid == createdRole1.uid }) {
            "Root admin should NOT see account1's role when querying account2. Roles: ${items2.map { it.name }}"
        }

        items2.forEach { role ->
            assertEquals(account2User.accountUid, role.accountUid) {
                "Role ${role.name} should belong to account2 ${account2User.accountUid}, but belongs to ${role.accountUid}"
            }
        }
    }

    @Test
    fun testGetAccountRolesByUidWithAccountAdminCanAccessOwnAccount() {
        // Create first user in account - they become owner and get ACCOUNT_ADMIN role
        val accountOwnerDto = UserDto(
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

        // Verify that account owner has ACCOUNT_ADMIN role
        val ownerRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${accountOwner.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertTrue(ownerRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "Account owner should have ACCOUNT_ADMIN role. Assigned roles: ${ownerRoles.assignedRoles.map { it.name }}"
        }

        // Create a role in the account
        val roleDto = RoleDto(
            name = "Test Role for Account Admin",
            accountUid = accountOwner.accountUid!!,
            disabled = false,
            description = "Role for account admin test"
        )
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val accountAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = accountOwner.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        // Account admin CAN access roles for their OWN account
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${accountOwner.accountUid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(accountAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty()) {
            "Account admin should see roles from their own account"
        }

        assertTrue(items.any { it.uid == createdRole.uid }) {
            "Account admin should see created role. Roles: ${items.map { it.name }}"
        }

        items.forEach { role ->
            assertEquals(accountOwner.accountUid, role.accountUid) {
                "Role ${role.name} should belong to account admin's account ${accountOwner.accountUid}, but belongs to ${role.accountUid}"
            }
        }
    }

    @Test
    fun testGetAccountRolesByUidWithAccountAdminCannotAccessOtherAccount() {
        // Create first account with owner
        val account1OwnerDto = UserDto(
            firstName = "Account1",
            lastName = "Owner",
            email = "account1.owner@example.com",
            accountUid = null,
            username = "account1owner"
        )
        val account1Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account1OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Create second account with owner
        val account2OwnerDto = UserDto(
            firstName = "Account2",
            lastName = "Owner",
            email = "account2.owner@example.com",
            accountUid = null,
            username = "account2owner"
        )
        val account2Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account2OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Verify that account1 owner has ACCOUNT_ADMIN role
        val account1OwnerRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${account1Owner.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertTrue(account1OwnerRoles.assignedRoles.any { it.name == RoleName.ACCOUNT_ADMIN }) {
            "Account1 owner should have ACCOUNT_ADMIN role. Assigned roles: ${account1OwnerRoles.assignedRoles.map { it.name }}"
        }

        val account1AdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = account1Owner.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        // Account admin from account1 should NOT be able to access roles from account2
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${account2Owner.accountUid}/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(account1AdminJwt),
                argument
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status) {
            "Account admin should NOT have access to other account's roles. Expected FORBIDDEN status."
        }
    }

    @Test
    fun testGetAccountRolesByUidWithoutRequiredPermissions() {
        // Create first user in account - they become owner and get ACCOUNT_ADMIN role
        val accountOwnerDto = UserDto(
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

        // Create second user in same account - they will NOT get ACCOUNT_ADMIN role
        val regularUserDto = UserDto(
            firstName = "Regular",
            lastName = "User",
            email = "regular.user@example.com",
            accountUid = accountOwner.accountUid,
            username = "regularuser"
        )
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", regularUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Verify that regular user does NOT have ACCOUNT_ADMIN or ROOT_ADMIN roles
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

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${regularUser.accountUid}/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                argument
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status) {
            "Regular user without ROOT_ADMIN should get UNAUTHORIZED status"
        }
    }

    @Test
    fun testGetAccountRolesByUidWithNonExistentAccount() {
        val rootAdminUserDto = UserDto(
            firstName = "Root",
            lastName = "Admin",
            email = "root-admin@meshinspector.com",
            accountUid = meshLibWithRootAdminRole().uid,
            username = "rootadmin"
        )
        val rootAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", rootAdminUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Verify that root admin user has ROOT_ADMIN role
        val rootAdminRoles = client.toBlocking().retrieve(
            HttpRequest.GET<UserRolesDto>("/v1/users/${rootAdminUser.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserRolesDto::class.java
        )
        assertTrue(rootAdminRoles.assignedRoles.any { it.name == RoleName.ROOT_ADMIN }) {
            "Root admin user should have ROOT_ADMIN role. Assigned roles: ${rootAdminRoles.assignedRoles.map { it.name }}"
        }

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdminUser.uid!!.toString())

        val nonExistentAccountUid = UUID.randomUUID()

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/$nonExistentAccountUid/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(rootAdminJwt),
                argument
            )
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status) {
            "Should return NOT_FOUND when account does not exist"
        }
    }

    @Test
    fun testGetAccountRolesByUidFromDifferentAccountShouldFail() {
        val account1OwnerDto = UserDto(
            firstName = "Account1",
            lastName = "Owner",
            email = "account1.owner.roles@example.com",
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
            email = "account2.owner.roles@example.com",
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

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        // Account admin from account1 should NOT be able to access roles from account2
        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/accounts/${account2Owner.accountUid}/roles")
                    .header("Accept", "application/json")
                    .bearerAuth(account1AdminJwt),
                argument
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status) {
            "Account admin should NOT have access to other account's roles. Expected FORBIDDEN status."
        }
    }

    @Test
    fun testGetAccountUsersByUidWithRootAdminPermission() {
        val account1OwnerDto = UserDto(
            firstName = "Account1",
            lastName = "Owner",
            email = "account1.owner.users@example.com",
            accountUid = null,
            username = "account1ownerusers"
        )
        val account1Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account1OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account1MemberDto = UserDto(
            firstName = "Account1",
            lastName = "Member",
            email = "account1.member.users@example.com",
            accountUid = account1Owner.accountUid,
            username = "account1memberusers"
        )
        val account1Member = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account1MemberDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val account2OwnerDto = UserDto(
            firstName = "Account2",
            lastName = "Owner",
            email = "account2.owner.users@example.com",
            accountUid = null,
            username = "account2ownerusers"
        )
        val account2Owner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", account2OwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val rootAdminUserDto = UserDto(
            firstName = "Root",
            lastName = "Admin",
            email = "root-admin-users@meshinspector.com",
            accountUid = meshLibWithRootAdminRole().uid,
            username = "rootadminusers"
        )
        val rootAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", rootAdminUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdminUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/${account1Owner.accountUid}/users")
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = response.items as List<UsersListItemDto>

        assertEquals(
            setOf(account1Owner.uid.toString(), account1Member.uid.toString()),
            items.map { it.uid }.toSet()
        ) {
            "Only account1 users should be returned. Users: ${items.map { it.email }}"
        }

        assertFalse(items.any { it.uid == account2Owner.uid.toString() }) {
            "Account2 owner should NOT be returned when querying account1. Users: ${items.map { it.email }}"
        }

        items.forEach { user ->
            assertEquals(account1Owner.accountUid, user.accountUid) {
                "User ${user.email} should belong to account1 ${account1Owner.accountUid}, but belongs to ${user.accountUid}"
            }
        }

        val owner = items.first { it.uid == account1Owner.uid.toString() }
        assertTrue(owner.roles.contains(RoleName.ACCOUNT_ADMIN)) {
            "Account owner should have ACCOUNT_ADMIN in the roles list. Roles: ${owner.roles}"
        }

        val filteredResponse = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<UsersListItemDto>>(
                "/v1/accounts/${account1Owner.accountUid}/users?searchTerm=account1.member.users"
            )
                .header("Accept", "application/json")
                .bearerAuth(rootAdminJwt),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val filteredItems = filteredResponse.items as List<UsersListItemDto>

        assertEquals(listOf(account1Member.uid.toString()), filteredItems.map { it.uid }) {
            "searchTerm should filter account users. Users: ${filteredItems.map { it.email }}"
        }
    }

    @Test
    fun testGetAccountUsersByUidWithoutRequiredPermissions() {
        // Create first user in account - they become owner and get ACCOUNT_ADMIN role
        val accountOwnerDto = UserDto(
            firstName = "Account",
            lastName = "Owner",
            email = "account.owner.users@example.com",
            accountUid = null,
            username = "accountownerusers"
        )
        val accountOwner = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", accountOwnerDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        // Create second user in the same account - they will NOT get ACCOUNT_ADMIN role
        val regularUserDto = UserDto(
            firstName = "Regular",
            lastName = "User",
            email = "regular.user.users@example.com",
            accountUid = accountOwner.accountUid,
            username = "regularuserusers"
        )
        val regularUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", regularUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val regularUserJwt = userGeneratorForSecurityPass.generateTestJwt(sub = regularUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/${regularUser.accountUid}/users")
                    .header("Accept", "application/json")
                    .bearerAuth(regularUserJwt),
                argument
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status) {
            "Regular user without ROOT_ADMIN should get UNAUTHORIZED status"
        }
    }

    @Test
    fun testGetAccountUsersByUidWithNonExistentAccount() {
        val rootAdminUserDto = UserDto(
            firstName = "Root",
            lastName = "Admin",
            email = "root-admin-missing-users@meshinspector.com",
            accountUid = meshLibWithRootAdminRole().uid,
            username = "rootadminmissingusers"
        )
        val rootAdminUser = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/?appName=SMILEINSPECTOR", rootAdminUserDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            UserDto::class.java
        )

        val rootAdminJwt = userGeneratorForSecurityPass.generateTestJwt(sub = rootAdminUser.uid!!.toString())

        val argument = Argument.of(
            PaginatedResponse::class.java,
            UsersListItemDto::class.java
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PaginatedResponse<UsersListItemDto>>("/v1/accounts/${UUID.randomUUID()}/users")
                    .header("Accept", "application/json")
                    .bearerAuth(rootAdminJwt),
                argument
            )
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status) {
            "Should return NOT_FOUND when account does not exist"
        }
    }
}
