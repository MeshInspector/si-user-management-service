package com.adalisk.services.controller

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.GroupRolesDto
import com.adalisk.services.dto.PermissionsListDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RolePermissionsDto
import com.adalisk.services.dto.RoleStatusUpdateDto
import com.adalisk.services.dto.RoleUsersDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
class AccountAdminRoleManagementTest {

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
    lateinit var userGroupRepository: UserGroupRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    private val rootJwt get() = userGeneratorForSecurityPass.generateTestJwt()

    @BeforeEach
    fun clearDatabase() = runBlocking {
        accountHierarchyRepository.deleteAll()
        userRoleRepository.deleteAll()
        userGroupRepository.deleteAll()
        groupRoleRepository.deleteAll()
        groupRepository.deleteAll()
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
        Unit
    }

    private fun createAccountOwner(email: String): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=${AppName.SMILEINSPECTOR}",
                UserDto(firstName = "Owner", lastName = email, email = email, accountUid = null, username = email),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

    private fun jwtOf(user: UserDto) = userGeneratorForSecurityPass.generateTestJwt(sub = user.uid.toString())

    private fun roleIn(user: UserDto, roleName: String): Role = runBlocking {
        val account = accountRepository.findByUid(user.accountUid!!)!!
        roleRepository.findRoleByName(account.id, roleName)!!
    }

    private fun <T> exchange(request: MutableHttpRequest<T>, jwt: String) =
        client.toBlocking().exchange(request.bearerAuth(jwt), Any::class.java)

    private fun statusOf(request: MutableHttpRequest<*>, jwt: String): HttpStatus =
        assertThrows<HttpClientResponseException> { exchange(request, jwt) }.status

    private fun createRole(jwt: String, accountUid: UUID, name: String = "Custom Role"): RoleDto =
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", RoleDto(name = name, accountUid = accountUid)).bearerAuth(jwt),
            RoleDto::class.java,
        )

    private fun accountPermissions(jwt: String) =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/current/permissions").bearerAuth(jwt),
            PermissionsListDto::class.java,
        ).permissions

    private fun rolePermissions(jwt: String, roleUid: UUID) =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/roles/$roleUid/permissions").bearerAuth(jwt),
            RolePermissionsDto::class.java,
        )

    @Test
    fun testMigrationMarksRestrictedTemplatesAsNotClientEditable() = runBlocking {
        listOf(RoleName.ACCOUNT_OWNER, RoleName.SUB_ACCOUNT_MANAGER, RoleName.MANAGE_EXTERNAL_IDP, RoleName.WEBHOOK_ADMINISTRATOR, RoleName.REGION_ADMINISTRATOR)
            .forEach { assertFalse(roleTemplateRepository.findByRoleName(it)!!.clientEditable) { it } }
        assertTrue(roleTemplateRepository.findByRoleName(RoleName.ACCOUNT_ADMIN)!!.clientEditable)
        assertTrue(roleTemplateRepository.findByRoleName(RoleName.TECHNICIAN)!!.clientEditable)
    }

    @Test
    fun testRoleFromRestrictedTemplateIsNotClientEditable() {
        val owner = createAccountOwner("owner@example.com")

        val ownerRole = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/roles/${roleIn(owner, RoleName.ACCOUNT_OWNER).uid}").bearerAuth(jwtOf(owner)),
            RoleDto::class.java,
        )

        assertFalse(ownerRole.clientEditable)
        assertTrue(roleIn(owner, RoleName.ACCOUNT_ADMIN).clientEditable)
    }

    @Test
    fun testAccountAdminCannotModifyNotClientEditableRole() {
        val owner = createAccountOwner("owner@example.com")
        val jwt = jwtOf(owner)
        val ownerRole = roleIn(owner, RoleName.ACCOUNT_OWNER)
        val permission = runBlocking { permissionRepository.findByCode(Permission.ACCOUNT_OWNER) }

        val update = RoleDto(name = "Renamed", accountUid = owner.accountUid!!)
        assertEquals(HttpStatus.FORBIDDEN, statusOf(HttpRequest.PUT("/v1/roles/${ownerRole.uid}", update), jwt))
        assertEquals(HttpStatus.FORBIDDEN, statusOf(HttpRequest.DELETE<Any>("/v1/roles/${ownerRole.uid}"), jwt))
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.PATCH("/v1/roles/${ownerRole.uid}", RoleStatusUpdateDto(enabled = false)), jwt),
        )
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.DELETE<Any>("/v1/roles/${ownerRole.uid}/permissions/${permission.uid}"), jwt),
        )
        assertEquals(RoleName.ACCOUNT_OWNER, runBlocking { roleRepository.findByUid(ownerRole.uid)!! }.name)
    }

    @Test
    fun testRootAdminCanModifyNotClientEditableRole() {
        val owner = createAccountOwner("owner@example.com")
        val ownerRole = roleIn(owner, RoleName.ACCOUNT_OWNER)

        val updated = client.toBlocking().retrieve(
            HttpRequest.PUT(
                "/v1/roles/${ownerRole.uid}",
                RoleDto(name = "Renamed Owner", accountUid = owner.accountUid!!),
            ).bearerAuth(rootJwt),
            RoleDto::class.java,
        )

        assertEquals("Renamed Owner", updated.name)
        assertFalse(updated.clientEditable)
    }

    @Test
    fun testAccountAdminCannotAssignPermissionMissingFromAccount() {
        val owner = createAccountOwner("owner@example.com")
        val jwt = jwtOf(owner)
        val role = createRole(jwt, owner.accountUid!!)
        val foreign = runBlocking { permissionRepository.findByCode(Permission.MANAGE_SUB_ACCOUNTS) }

        assertFalse(accountPermissions(jwt).any { it.code == Permission.MANAGE_SUB_ACCOUNTS })
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/roles/${role.uid}/permissions/${foreign.uid}", ""), jwt),
        )
        assertTrue(rolePermissions(jwt, role.uid!!).assignedPermissions.isEmpty())
    }

    @Test
    fun testAccountAdminSeesOnlyAccountPermissionsAsAvailable() {
        val owner = createAccountOwner("owner@example.com")
        val jwt = jwtOf(owner)
        val role = createRole(jwt, owner.accountUid!!)
        val accountCodes = accountPermissions(jwt).map { it.code }.toSet()

        val available = rolePermissions(jwt, role.uid!!).availablePermissions.map { it.code }.toSet()

        assertEquals(accountCodes, available)
        assertTrue(rolePermissions(rootJwt, role.uid).availablePermissions.any { it.code == Permission.MANAGE_SUB_ACCOUNTS })
    }

    @Test
    fun testAccountAdminAssignsAccountPermissionAndResetsAutoUpgrade() {
        val owner = createAccountOwner("owner@example.com")
        val jwt = jwtOf(owner)
        val technician = roleIn(owner, RoleName.TECHNICIAN)
        runBlocking {
            technician.autoUpgradePermissionList = true
            roleRepository.update(technician)
        }
        val permission = rolePermissions(jwt, technician.uid).availablePermissions.first()

        exchange(HttpRequest.POST("/v1/roles/${technician.uid}/permissions/${permission.uid}", ""), jwt)

        assertTrue(rolePermissions(jwt, technician.uid).assignedPermissions.any { it.uid == permission.uid })
        assertFalse(runBlocking { roleRepository.findByUid(technician.uid)!! }.autoUpgradePermissionList)
    }

    @Test
    fun testUnassignPermissionResetsAutoUpgrade() {
        val owner = createAccountOwner("owner@example.com")
        val jwt = jwtOf(owner)
        val technician = roleIn(owner, RoleName.TECHNICIAN)
        runBlocking {
            technician.autoUpgradePermissionList = true
            roleRepository.update(technician)
        }
        val permission = rolePermissions(jwt, technician.uid).assignedPermissions.first()

        exchange(HttpRequest.DELETE<Any>("/v1/roles/${technician.uid}/permissions/${permission.uid}"), jwt)

        assertFalse(rolePermissions(jwt, technician.uid).assignedPermissions.any { it.uid == permission.uid })
        assertFalse(runBlocking { roleRepository.findByUid(technician.uid)!! }.autoUpgradePermissionList)
    }

    @Test
    fun testUpdateRoleKeepsAutoUpgradeFlag() {
        val owner = createAccountOwner("owner@example.com")
        val technician = roleIn(owner, RoleName.TECHNICIAN)
        runBlocking {
            technician.autoUpgradePermissionList = true
            roleRepository.update(technician)
        }

        exchange(
            HttpRequest.PUT(
                "/v1/roles/${technician.uid}",
                RoleDto(name = "Technician", accountUid = owner.accountUid!!, autoAssignToUsers = true),
            ),
            jwtOf(owner),
        )

        val updated = runBlocking { roleRepository.findByUid(technician.uid)!! }
        assertTrue(updated.autoUpgradePermissionList)
        assertTrue(updated.autoAssignToUsers)
    }

    @Test
    fun testEnablingAutoAssignOnUpdateLeavesExistingUsersAndGroupsUntouched() {
        val owner = createAccountOwner("owner@example.com")
        val accountUid = owner.accountUid!!
        val jwt = jwtOf(owner)
        val group = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", GroupDto(name = "Existing Group", accountUid = accountUid)).bearerAuth(jwt),
            GroupDto::class.java,
        )
        val role = createRole(jwt, accountUid)

        exchange(
            HttpRequest.PUT(
                "/v1/roles/${role.uid}",
                role.copy(autoAssignToUsers = true, autoAssignToGroups = true),
            ),
            jwt,
        )

        val roleUsers = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/roles/${role.uid}/users").bearerAuth(jwt),
            RoleUsersDto::class.java,
        )
        val groupRoles = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/groups/${group.uid}/roles").bearerAuth(jwt),
            GroupRolesDto::class.java,
        )
        assertTrue(roleUsers.assignedUsers.isEmpty())
        assertFalse(groupRoles.assignedRoles.any { it.uid == role.uid })
    }

    @Test
    fun testAccountAdminCannotManageRolesAndGroupsOfAnotherAccount() {
        val owner = createAccountOwner("owner@example.com")
        val other = createAccountOwner("other@example.com")
        val otherAccountUid = other.accountUid!!
        val jwt = jwtOf(owner)
        val otherRole = createRole(jwtOf(other), otherAccountUid)
        val otherGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", GroupDto(name = "Other Group", accountUid = otherAccountUid))
                .bearerAuth(jwtOf(other)),
            GroupDto::class.java,
        )
        val permission = rolePermissions(jwtOf(other), otherRole.uid!!).availablePermissions.first()

        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/roles/", RoleDto(name = "Intruder", accountUid = otherAccountUid)), jwt),
        )
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.PUT("/v1/roles/${otherRole.uid}", otherRole.copy(name = "Hijacked")), jwt),
        )
        assertEquals(HttpStatus.FORBIDDEN, statusOf(HttpRequest.DELETE<Any>("/v1/roles/${otherRole.uid}"), jwt))
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/roles/${otherRole.uid}/permissions/${permission.uid}", ""), jwt),
        )
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/groups/", GroupDto(name = "Intruder", accountUid = otherAccountUid)), jwt),
        )
        assertEquals(HttpStatus.FORBIDDEN, statusOf(HttpRequest.DELETE<Any>("/v1/groups/${otherGroup.uid}"), jwt))
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/groups/${otherGroup.uid}/roles/${otherRole.uid}", ""), jwt),
        )
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.POST("/v1/users/${other.uid}/groups/${otherGroup.uid}", ""), jwt),
        )
    }
}
