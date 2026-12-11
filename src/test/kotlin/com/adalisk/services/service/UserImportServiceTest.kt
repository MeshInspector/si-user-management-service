package com.adalisk.services.service

import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.cache.CacheClient
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.exceptions.ObjectNotFoundException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito
import org.mockito.Mockito.never
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.spy
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import java.util.UUID

class UserImportServiceTest {

    private lateinit var cognitoClient: CognitoIdentityProviderClient
    private lateinit var userService: UserService
    private lateinit var roleRepository: RoleRepository
    private lateinit var userRepository: UserRepository
    private lateinit var userRoleRepository: UserRoleRepository
    private lateinit var userGroupRepository: UserGroupRepository
    private lateinit var backgroundTaskManager: BackgroundTaskManager
    private lateinit var accountRepository: AccountRepository
    private lateinit var rolePermissionRepository: RolePermissionRepository
    private lateinit var cacheClient: CacheClient
    private lateinit var accountService: AccountService

    private lateinit var userImportService: UserImportService
    private lateinit var cognitoClientService: CognitoIdentityProviderWrapper
    private lateinit var adminRole: Role
    private lateinit var account: Account

    private val userPoolId = "test-user-pool-id"

    @BeforeEach
    fun setup() {
        cognitoClient = Mockito.mock(CognitoIdentityProviderClient::class.java)
        userService = Mockito.mock(UserService::class.java)
        roleRepository = Mockito.mock(RoleRepository::class.java)
        userRepository = Mockito.mock(UserRepository::class.java)
        userRoleRepository = Mockito.mock(UserRoleRepository::class.java)
        userGroupRepository = Mockito.mock(UserGroupRepository::class.java)
        backgroundTaskManager = Mockito.mock(BackgroundTaskManager::class.java)
        cognitoClientService = Mockito.mock(CognitoIdentityProviderWrapper::class.java)
        accountRepository = Mockito.mock(AccountRepository::class.java)
        rolePermissionRepository = Mockito.mock(RolePermissionRepository::class.java)
        cacheClient = Mockito.mock(CacheClient::class.java)
        accountService = Mockito.mock(AccountService::class.java)
        userImportService = UserImportService(
            userService,
            userPoolId,
            roleRepository,
            accountRepository,
            userRepository,
            rolePermissionRepository,
            userRoleRepository,
            userGroupRepository,
            backgroundTaskManager,
            cognitoClientService,
            cacheClient,
            accountService
        )

        adminRole = Role(
            id = 1L,
            uid = UUID.randomUUID(),
            name = RoleName.ROOT_ADMIN,
            accountId = 1L,
            systemRole = true
        )
        account = Account(
            uid = UUID.randomUUID(),
            accountName = "Test Account",
            appName = AppName.MESHINSPECTOR,
            systemAccount = true
        )

    }

    @Test
    fun testImportOneValidUser() = runTest {
        val userDto = createUserDto(
            email = "test@example.com",
            firstName = "John",
            lastName = "Doe"
        )
        val expectedAccountDto = AccountDto(
            accountName = "John Doe Account",
            appName = AppName.MESHINSPECTOR
        )

        whenever(userService.userExists(userDto.uid!!)).thenReturn(false)
        whenever(userService.formAccountName(eq(userDto))).thenReturn("John Doe Account")
        whenever(accountService.createAccount(eq(expectedAccountDto))).thenReturn(account)
        whenever(userService.createUserInAccount(eq(userDto), eq(account))).thenReturn(
            User(
                uid = userDto.uid,
                firstName = "John",
                lastName = "Doe",
                email = "test@example.com",
                accountId = account.id,
                username = "Doe"
            )
        )
        userImportService.importOneUser(userDto)

        verify(userService).userExists(userDto.uid)
        verify(userService).formAccountName(eq(userDto))
        verify(accountService).createAccount(eq(expectedAccountDto))
        verify(userService).createUserInAccount(eq(userDto), eq(account))
    }

    @Test
    fun testImportOneUserThatAlreadyExists() = runTest {
        val userDto = createUserDto(email = "test@example.com", firstName = "John", lastName = "Doe")
        val updateUserDto = makeUpdateUserDto(firstName = "John", lastName = "Doe")
        val updatedUserDto = userDto.copy(accountUid = account.uid)
        val userEntity = User(
            uid = userDto.uid!!,
            firstName = "John",
            lastName = "Doe",
            email = "test@example.com",
            accountId = account.id,
            username = "Doe"
        )

        whenever(userService.userExists(userDto.uid)).thenReturn(true)
        whenever(userService.updateUser(eq(userDto.uid), eq(updateUserDto), eq(false))).thenReturn(updatedUserDto)
        whenever(accountRepository.findByUid(eq(account.uid))).thenReturn(account)
        whenever(userRepository.findByUid(eq(userDto.uid))).thenReturn(userEntity)
        whenever(userService.assignDefaultRolesOnUser(eq(userEntity), eq(account))).thenReturn(emptyList())
        whenever(userService.assignAutoAssignableRolesOnUser(eq(userEntity), eq(account))).thenReturn(emptyList())
        whenever(userService.assignRootAdminRoleIfNeeded(eq(userEntity), eq(account))).thenReturn(Unit)
        userImportService.importOneUser(userDto)

        verify(userService).userExists(userDto.uid)
        verify(userService).updateUser(eq(userDto.uid), eq(updateUserDto), eq(false))
        verify(accountRepository).findByUid(eq(account.uid))
        verify(userRepository).findByUid(eq(userDto.uid))
        verify(userService).assignDefaultRolesOnUser(eq(userEntity), eq(account))
        verify(userService).assignAutoAssignableRolesOnUser(eq(userEntity), eq(account))
        verify(userService).assignRootAdminRoleIfNeeded(eq(userEntity), eq(account))
        verify(userService, never()).createUserInAccount(any(), any())
    }

    @Test
    fun testImportDisabledUser() = runTest {
        val userDto = createUserDto(
            email = "disabled@example.com",
            firstName = "John",
            lastName = "Doe",
            enabled = false
        )
        val expectedAccountDto = AccountDto(
            accountName = "John Doe Account",
            appName = AppName.MESHINSPECTOR
        )
        val createdUser = User(
            uid = userDto.uid!!,
            firstName = "John",
            lastName = "Doe",
            email = "disabled@example.com",
            accountId = account.id,
            username = "Doe",
            disabled = true
        )

        whenever(userService.userExists(userDto.uid)).thenReturn(false)
        whenever(userService.formAccountName(eq(userDto))).thenReturn("John Doe Account")
        whenever(accountService.createAccount(eq(expectedAccountDto))).thenReturn(account)
        whenever(userService.createUserInAccount(eq(userDto), eq(account))).thenReturn(createdUser)
        userImportService.importOneUser(userDto)

        verify(userService).userExists(userDto.uid)
        verify(userService).formAccountName(eq(userDto))
        verify(accountService).createAccount(eq(expectedAccountDto))
        verify(userService).createUserInAccount(eq(userDto), eq(account))
    }

    @Test
    fun testImportMeshInspectorUser() = runTest {
        val userDto = createUserDto(
            email = "test@meshinspector.com",
            firstName = "John",
            lastName = "Doe"
        )
        val expectedAccountDto = AccountDto(
            accountName = "John Doe Account",
            appName = AppName.MESHINSPECTOR
        )
        val user = User(
            email = "test@meshinspector.com",
            username = userDto.uid.toString(),
            firstName = "John",
            lastName = "Doe",
            uid = userDto.uid!!,
            accountId = account.id,
        )
        whenever(userService.userExists(userDto.uid)).thenReturn(false)
        whenever(userService.formAccountName(eq(userDto))).thenReturn("John Doe Account")
        whenever(accountService.createAccount(eq(expectedAccountDto))).thenReturn(account)
        whenever(userService.createUserInAccount(eq(userDto), eq(account))).thenReturn(user)

        userImportService.importOneUser(userDto)

        verify(userService).userExists(userDto.uid)
        verify(userService).formAccountName(eq(userDto))
        verify(accountService).createAccount(eq(expectedAccountDto))
        verify(userService).createUserInAccount(eq(userDto), eq(account))
    }

    @Test
    fun testImportAllUsersChunk() = runTest {
        val userDto1 = createUserDto(
            email = "user1@example.com",
            firstName = "User",
            lastName = "One"
        )
        val userDto2 = createUserDto(
            email = "user2@example.com",
            firstName = "User",
            lastName = "Two"
        )
        val users = listOf(userDto1, userDto2)
        val expectedAccountDto = AccountDto(
            accountName = "Test Account",
            appName = AppName.MESHINSPECTOR
        )

        whenever(userService.userExists(any())).thenReturn(false)
        whenever(userService.formAccountName(any())).thenReturn("Test Account")
        whenever(accountService.createAccount(eq(expectedAccountDto))).thenReturn(account)
        whenever(userService.createUserInAccount(any(), eq(account))).thenReturn(
            User(
                uid = UUID.randomUUID(),
                firstName = "User",
                lastName = "Stub",
                email = "stub@example.com",
                accountId = account.id,
                username = "stub"
            )
        )
        userImportService.importUsersChunk(users)

        verify(userService, times(2)).userExists(any())
        verify(userService, times(2)).formAccountName(any())
        verify(accountService, times(2)).createAccount(eq(expectedAccountDto))
        verify(userService, times(2)).createUserInAccount(any(), eq(account))
    }

    @Test
    fun testImportAllUsers() = runTest {
        val expectedCount = 5
        whenever(cognitoClientService.iterateOverAllUsers(any())).thenReturn(expectedCount)

        val result = userImportService.importAllUsers()

        verify(cognitoClientService).iterateOverAllUsers(any())
        assertEquals(expectedCount, result)
    }

    @Test
    fun testReImportAllUsersAsync() = runTest {
        userImportService.reImportUsersAsync()

        verify(backgroundTaskManager).runBackground(any())
    }

    @Test
    fun testBackgroundTaskExecutesCleanAndReImport() = runTest {
        val userImportServiceSpy = spy(userImportService)
        userImportServiceSpy.reImportUsersAsync()
        verify(backgroundTaskManager).runBackground(any())
    }

    @Test
    fun testImportUserByEmailSuccess() = runTest {
        val email = "test@example.com"
        val userDto = createUserDto(
            email = email,
            firstName = "John",
            lastName = "Doe"
        )
        val expectedAccountDto = AccountDto(
            accountName = "John Doe Account",
            appName = AppName.MESHINSPECTOR
        )
        val createdUser = User(
            uid = userDto.uid!!,
            firstName = "John",
            lastName = "Doe",
            email = email,
            accountId = account.id,
            username = "Doe"
        )

        whenever(cognitoClientService.findUsersByEmail(email)).thenReturn(listOf(userDto))
        whenever(userService.userExists(userDto.uid)).thenReturn(false)
        whenever(userService.formAccountName(eq(userDto))).thenReturn("John Doe Account")
        whenever(accountService.createAccount(eq(expectedAccountDto))).thenReturn(account)
        whenever(userService.createUserInAccount(eq(userDto), eq(account))).thenReturn(createdUser)

        val result = userImportService.importUserByEmail(email)

        verify(cognitoClientService).findUsersByEmail(email)
        verify(userService).userExists(userDto.uid)
        verify(userService).formAccountName(eq(userDto))
        verify(accountService).createAccount(eq(expectedAccountDto))
        verify(userService).createUserInAccount(eq(userDto), eq(account))
        assertEquals(1, result)
    }

    @Test
    fun testImportUserByEmailUserNotFound() = runTest {
        val email = "nonexistent@example.com"

        whenever(cognitoClientService.findUsersByEmail(email)).thenReturn(emptyList())

        val exception = assertThrows<ObjectNotFoundException> {
            userImportService.importUserByEmail(email)
        }

        verify(cognitoClientService).findUsersByEmail(email)
        verify(userService, never()).userExists(any())
        verify(userService, never()).createUserInAccount(any(), any())
        assertTrue(exception.message?.contains("User with email $email not found") == true)
    }

    private fun createUserDto(
        email: String,
        firstName: String,
        lastName: String,
        enabled: Boolean = true
    ): UserDto {
        return UserDto(
            uid = UUID.randomUUID(),
            firstName = firstName,
            lastName = lastName,
            email = email,
            disabled = !enabled,
            username = "Doe",
        )
    }

    private fun makeUpdateUserDto(
        firstName: String,
        lastName: String,
        enabled: Boolean = true
    ): UpdateUserDto {
        return UpdateUserDto(
            firstName = firstName,
            lastName = lastName,
            disabled = !enabled,
        )
    }
}
