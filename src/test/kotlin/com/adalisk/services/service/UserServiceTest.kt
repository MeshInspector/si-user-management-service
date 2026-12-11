package com.adalisk.services.service

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.Group
import com.adalisk.services.entity.GroupRole
import com.adalisk.services.entity.Permission
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RolePermission
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserGroup
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.test.annotation.MockBean
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.whenever
import org.mockito.kotlin.wheneverBlocking
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class UserServiceTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    lateinit var userService: UserService

    @Inject
    lateinit var accessControlService: AccessControlService

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var userGroupRepository: UserGroupRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    private lateinit var account: Account
    private lateinit var user: User
    private lateinit var role1: Role
    private lateinit var role2: Role
    private lateinit var role3: Role
    private lateinit var permission1: Permission
    private lateinit var permission2: Permission
    private lateinit var permission3: Permission
    private lateinit var group: Group

    private lateinit var cognitoWrapper: CognitoIdentityProviderWrapper
    private lateinit var keycloakWrapper: KeycloakAdminWrapper

    @MockBean(CognitoIdentityProviderWrapper::class)
    fun cognitoIdentityProviderWrapper(): CognitoIdentityProviderWrapper = mock<CognitoIdentityProviderWrapper>()
        .also { cognitoWrapper = it }

    @MockBean(KeycloakAdminWrapper::class)
    fun keycloakAdminWrapper(): KeycloakAdminWrapper = mock<KeycloakAdminWrapper> {
        onBlocking { deleteUser(any()) } doThrow RuntimeException("Keycloak is unreachable")
        onBlocking { setUserEnabled(any(), any()) } doThrow RuntimeException("Keycloak is unreachable")
    }.also { keycloakWrapper = it }

    @MockBean(AccessControlService::class)
    fun accessControlService(): AccessControlService = mock {
        onBlocking { canViewAccount(any()) } doReturn true
        onBlocking { canManageAccount(any()) } doReturn true
        onBlocking { canManageUsersInAccount(any()) } doReturn true
        onBlocking { canSwitchUserBetweenAccounts(any(), any()) } doReturn true
    }

    @BeforeEach
    fun setup() = runBlocking {
        userRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        userGroupRepository.deleteAll()
        groupRoleRepository.deleteAll()
        roleRepository.deleteAll()
        permissionRepository.deleteAll()
        groupRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        account = accountRepository.save(
            Account(
                uid = UUID.randomUUID(),
                accountName = "Test Account",
                accountOwnerId = null,
                disabled = false,
                appName = AppName.SMILEINSPECTOR
            )
        )
        accountBillingStateRepository.save(
            AccountBillingState(
                accountId = account.id,
                planCode = BillingPlan.PlanCode.TRIAL,
                planName = BillingPlan.PlanName.TRIAL,
                billingPlanStatus = BillingPlanStatus.TRIAL,
                accessStatus = AccessStatus.ACTIVE,
                canPerformBillableOperations = true,
            )
        )

        user = userRepository.save(
            User(
                uid = UUID.randomUUID(),
                firstName = "Test",
                lastName = "User",
                email = "test.user@example.com",
                accountId = account.id,
                username = "testuser"
            )
        )

        role1 = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Role 1",
                accountId = account.id,
                description = "Test Role 1"
            )
        )

        role2 = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Role 2",
                accountId = account.id,
                description = "Test Role 2"
            )
        )

        role3 = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Role 3",
                accountId = account.id,
                description = "Test Role 3"
            )
        )

        permission1 = permissionRepository.save(
            Permission(
                uid = UUID.randomUUID(),
                name = "Permission 1",
                code = "permission.1",
                description = "Test Permission 1"
            )
        )

        permission2 = permissionRepository.save(
            Permission(
                uid = UUID.randomUUID(),
                name = "Permission 2",
                code = "permission.2",
                description = "Test Permission 2"
            )
        )

        permission3 = permissionRepository.save(
            Permission(
                uid = UUID.randomUUID(),
                name = "Permission 3",
                code = "permission.3",
                description = "Test Permission 3"
            )
        )

        group = groupRepository.save(
            Group(
                uid = UUID.randomUUID(),
                name = "Test Group",
                accountId = account.id
            )
        )
    }

    @Test
    fun testGetUserEffectivePermissionsWithTwoDirectRoles() = runBlocking {
        rolePermissionRepository.save(RolePermission(roleId = role1.id, permissionId = permission1.id))
        rolePermissionRepository.save(RolePermission(roleId = role2.id, permissionId = permission2.id))

        userRoleRepository.save(UserRole(userId = user.id, roleId = role1.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role2.id))
        val effectivePermissions = userService.getUserEffectivePermissions(user.uid)

        assertNotNull(effectivePermissions)
        assertEquals(user.uid, effectivePermissions.userUid)
        assertEquals(user.email, effectivePermissions.userEmail)
        assertEquals(account.uid, effectivePermissions.accountUid)
        assertEquals(account.accountName, effectivePermissions.accountName)
        assertEquals(2, effectivePermissions.permissions.size)

        val permissionCodes = effectivePermissions.permissions.map { it.permissionCode }.toSet()
        assertTrue(permissionCodes.contains(permission1.code))
        assertTrue(permissionCodes.contains(permission2.code))
    }

    @Test
    fun testGetUserEffectivePermissionsWithRolesAndGroup() = runBlocking {
        rolePermissionRepository.save(RolePermission(roleId = role1.id, permissionId = permission1.id))
        rolePermissionRepository.save(RolePermission(roleId = role2.id, permissionId = permission2.id))
        rolePermissionRepository.save(RolePermission(roleId = role3.id, permissionId = permission3.id))

        userRoleRepository.save(UserRole(userId = user.id, roleId = role1.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role2.id))

        userGroupRepository.save(UserGroup(userId = user.id, groupId = group.id))

        groupRoleRepository.save(GroupRole(groupId = group.id, roleId = role3.id))

        val effectivePermissions = userService.getUserEffectivePermissions(user.uid)

        assertNotNull(effectivePermissions)
        assertEquals(user.uid, effectivePermissions.userUid)
        assertEquals(user.email, effectivePermissions.userEmail)
        assertEquals(account.uid, effectivePermissions.accountUid)
        assertEquals(account.accountName, effectivePermissions.accountName)
        assertEquals(3, effectivePermissions.permissions.size)

        val permissionCodes = effectivePermissions.permissions.map { it.permissionCode }.toSet()
        assertTrue(permissionCodes.contains(permission1.code))
        assertTrue(permissionCodes.contains(permission2.code))
        assertTrue(permissionCodes.contains(permission3.code))
    }

    @Test
    fun testGetUserEffectivePermissionsWithDisabledGroup() = runBlocking {
        rolePermissionRepository.save(RolePermission(roleId = role1.id, permissionId = permission1.id))
        rolePermissionRepository.save(RolePermission(roleId = role3.id, permissionId = permission3.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role1.id))
        userGroupRepository.save(UserGroup(userId = user.id, groupId = group.id))
        groupRoleRepository.save(GroupRole(groupId = group.id, roleId = role3.id))
        group.disabled = true
        groupRepository.update(group)
        val effectivePermissions = userService.getUserEffectivePermissions(user.uid)

        assertNotNull(effectivePermissions)
        assertEquals(user.uid, effectivePermissions.userUid)
        assertEquals(user.email, effectivePermissions.userEmail)
        assertEquals(account.uid, effectivePermissions.accountUid)
        assertEquals(account.accountName, effectivePermissions.accountName)
        assertEquals(1, effectivePermissions.permissions.size)

        val permissionCodes = effectivePermissions.permissions.map { it.permissionCode }.toSet()
        assertTrue(permissionCodes.contains(permission1.code))
        assertFalse(permissionCodes.contains(permission3.code))
    }

    @Test
    fun testGetUserEffectivePermissionsWithDisabledAccount() = runBlocking {
        rolePermissionRepository.save(RolePermission(roleId = role1.id, permissionId = permission1.id))
        rolePermissionRepository.save(RolePermission(roleId = role2.id, permissionId = permission2.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role1.id))
        userRoleRepository.save(UserRole(userId = user.id, roleId = role2.id))

        account.disabled = true
        accountRepository.update(account)

        val effectivePermissions = userService.getUserEffectivePermissions(user.uid)

        assertNotNull(effectivePermissions)
        assertEquals(user.uid, effectivePermissions.userUid)
        assertEquals(account.uid, effectivePermissions.accountUid)
        assertTrue(effectivePermissions.permissions.isEmpty())
    }

    @Test
    fun testGetUserRolesDeniedWithoutAccountAccess() {
        wheneverBlocking { accessControlService.canViewAccount(account.uid) }.thenReturn(false)

        val exception = assertThrows(IllegalAccessException::class.java) {
            runBlocking {
                userService.getUserRoles(user.uid)
            }
        }

        assertEquals(
            "Insufficient permissions to read user roles with uid: ${user.uid}",
            exception.message
        )
    }

    @Test
    fun testGetUserGroupsDeniedWithoutAccountAccess() {
        wheneverBlocking { accessControlService.canViewAccount(account.uid) }.thenReturn(false)

        val exception = assertThrows(IllegalAccessException::class.java) {
            runBlocking {
                userService.getUserGroups(user.uid)
            }
        }

        assertEquals(
            "Insufficient permissions to read user groups with uid: ${user.uid}",
            exception.message
        )
    }

    @Test
    fun testDeleteUserSucceedsWhenKeycloakIsUnavailable() = runBlocking {
        userService.deleteUser(user.uid)

        verifyBlocking(cognitoWrapper) { deleteUser("testuser") }
        assertNull(userRepository.findByUid(user.uid))
    }

    @Test
    fun testDisableUserSucceedsWhenKeycloakIsUnavailable() = runBlocking {
        val updated = userService.updateStatus(user.uid, false)

        assertTrue(updated.disabled)
        verifyBlocking(cognitoWrapper) { disableUser("testuser") }
        verifyBlocking(keycloakWrapper) { setUserEnabled(user.uid, false) }
        assertTrue(userRepository.findByUid(user.uid)!!.disabled)
    }
}
