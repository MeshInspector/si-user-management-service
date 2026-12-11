package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AppName
import com.adalisk.services.service.AccountService
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.RoleStatusUpdateDto
import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.dto.RoleUsersDto
import com.adalisk.services.dto.RoleWithTemplateDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplatePermissionRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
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
class RoleControllerTest {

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
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var roleTemplatePermissionRepository: RoleTemplatePermissionRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var account: Account

    lateinit var roleDto: RoleDto

    lateinit var userDto1: UserDto

    lateinit var userDto2: UserDto

    lateinit var adminRole: Role

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            roleTemplatePermissionRepository.deleteAll()
            roleTemplateRepository.deleteAll()
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            groupRoleRepository.deleteAll()
            groupRepository.deleteAll()
            roleRepository.deleteAll()
            permissionRepository.deleteAll()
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

            adminRole = Role(
                id = 1L,
                uid = UUID.randomUUID(),
                name = RoleName.ROOT_ADMIN,
                accountId = 1L,
                systemRole = true
            )
            roleRepository.save(adminRole)
            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)

            roleDto = RoleDto(
                name = "Test Role",
                accountUid = account.uid,
                disabled = false,
                description = "Test Role Description",
                autoAssignToUsers = false,
                autoAssignToGroups = false
            )

            userDto1 = UserDto(
                email = "test@example.com",
                accountUid = account.uid,
                firstName = "Test",
                lastName = "User1",
                disabled = false,
                username = "Doe",
            )

            userDto2 = UserDto(
                email = "test2@example.com",
                accountUid = account.uid,
                firstName = "Test2",
                lastName = "User2",
                disabled = false,
                username = "Doe",
            )
        }
    }

    @Test
    fun testGetRolesList() {
        val roleDto1 = RoleDto(
            name = "Test Role 1",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 1 Description",
            autoAssignToUsers = false,
            autoAssignToGroups = false
        )

        val roleDto2 = RoleDto(
            name = "Test Role 2",
            accountUid = account.uid,
            disabled = false,
            description = "Test Role 2 Description",
            autoAssignToUsers = true,
            autoAssignToGroups = true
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
        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/roles/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )
        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<RoleExtendedDto>

        assertNotNull(items)
        assertTrue(items.isNotEmpty())
        assertEquals(4, items.size)  // 3 roles: createdRole1, createdRole2, and the admin role created in BeforeEach

        val createdNames = setOf(createdRole1.name, createdRole2.name)
        val retrievedNames = items.map { it.name }.toSet()

        assertTrue(retrievedNames.containsAll(createdNames)) {
            "Retrieved roles do not contain all created roles. Created: $createdNames, Retrieved: $retrievedNames"
        }
    }

    @Test
    fun testCreateRole() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(createdRole)
        assertEquals(roleDto.name, createdRole.name)
        assertEquals(roleDto.accountUid, createdRole.accountUid)
        assertEquals(roleDto.disabled, createdRole.disabled)
        assertEquals(roleDto.description, createdRole.description)
        assertEquals(roleDto.autoAssignToUsers, createdRole.autoAssignToUsers)
        assertEquals(roleDto.autoAssignToGroups, createdRole.autoAssignToGroups)
        assertNotNull(createdRole.uid)
    }

    @Test
    fun testGetRoleByUid() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val retrievedRole = client.toBlocking().retrieve(
            HttpRequest.GET<RoleDto>("/v1/roles/${createdRole.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(retrievedRole)
        assertEquals(createdRole.uid, retrievedRole.uid)
        assertEquals(createdRole.name, retrievedRole.name)
        assertEquals(createdRole.accountUid, retrievedRole.accountUid)
        assertEquals(createdRole.disabled, retrievedRole.disabled)
        assertEquals(createdRole.description, retrievedRole.description)
        assertEquals(createdRole.autoAssignToUsers, retrievedRole.autoAssignToUsers)
        assertEquals(createdRole.autoAssignToGroups, retrievedRole.autoAssignToGroups)
    }

    @Test
    fun testUpdateRole() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val updatedRoleDto = RoleDto(
            name = "Updated Test Role",
            accountUid = account.uid,
            disabled = false,
            description = "Updated Test Role Description",
            uid = createdRole.uid,
            autoAssignToUsers = true,
            autoAssignToGroups = true
        )

        val updatedRole = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/roles/${createdRole.uid}", updatedRoleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(updatedRole)
        assertEquals(createdRole.uid, updatedRole.uid)
        assertEquals(updatedRoleDto.name, updatedRole.name)
        assertEquals(updatedRoleDto.accountUid, updatedRole.accountUid)
        assertEquals(updatedRoleDto.disabled, updatedRole.disabled)
        assertEquals(updatedRoleDto.description, updatedRole.description)
        assertEquals(updatedRoleDto.autoAssignToUsers, updatedRole.autoAssignToUsers)
        assertEquals(updatedRoleDto.autoAssignToGroups, updatedRole.autoAssignToGroups)
    }

    @Test
    fun testDeleteRole() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/roles/${createdRole.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<RoleDto>("/v1/roles/${createdRole.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                RoleDto::class.java
            )
        }
    }

    @Test
    fun testAssignAndUnassignPermissionFromRole() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val permissionDto = PermissionDto(
            name = "Test Permission",
            code = "TEST_PERMISSION",
            description = "Test Permission Description"
        )

        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${createdRole.uid}/permissions/${createdPermission.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )
        var resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/roles/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )
        @Suppress("UNCHECKED_CAST")
        var items = resp.items as List<RoleExtendedDto>

        var role = items.find { it.uid == createdRole.uid }
        assertNotNull(role)
        assertNotNull(role?.permissions)
        assertTrue(role?.permissions?.contains(createdPermission.name) == true)

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/roles/${createdRole.uid}/permissions/${createdPermission.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/roles/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        items = resp.items as List<RoleExtendedDto>

        role = items.find { it.uid == createdRole.uid }
        assertNotNull(role)
        assertNotNull(role?.permissions)
        assertTrue(role?.permissions?.contains(createdPermission.name) != true)
    }

    @Test
    fun testDisableRole() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(createdRole)
        assertEquals(false, createdRole.disabled)

        val statusUpdateDto = RoleStatusUpdateDto(enabled = false)
        val disabledRole = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/roles/${createdRole.uid}", statusUpdateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(disabledRole)
        assertEquals(createdRole.uid, disabledRole.uid)
        assertEquals(createdRole.name, disabledRole.name)
        assertEquals(createdRole.accountUid, disabledRole.accountUid)
        assertEquals(true, disabledRole.disabled)
    }

    @Test
    fun testSystemRoleOperations() {
        // Create a system role directly in the database
        val systemRole = runBlocking {
            roleRepository.save(
                com.adalisk.services.entity.Role(
                    uid = UUID.randomUUID(),
                    name = "System Role",
                    accountId = account.id,
                    disabled = false,
                    description = "System Role Description",
                    systemRole = true,
                    autoAssignToUsers = false,
                    autoAssignToGroups = false
                )
            )
        }

        // Try to update the system role
        val updatedRoleDto = RoleDto(
            name = "Updated System Role",
            accountUid = account.uid,
            disabled = false,
            description = "Updated System Role Description",
            uid = systemRole.uid
        )
        var exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PUT("/v1/roles/${systemRole.uid}", updatedRoleDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        var errorBody = exception.response.getBody(String::class.java).orElse(null)

        assertTrue(errorBody.contains("Cannot update system role"))

        // Try to disable the system role
        val statusUpdateDto = RoleStatusUpdateDto(enabled = false)
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/roles/${systemRole.uid}", statusUpdateDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot change status of system role"))

        // Try to delete the system role
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE("/v1/roles/${systemRole.uid}", "")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot delete system role"))

        // Verify that the system role still exists in the database
        val retrievedRole = runBlocking {
            roleRepository.findByUid(systemRole.uid)
        }
        assertNotNull(retrievedRole)
        assertEquals(systemRole.uid, retrievedRole?.uid)
        assertEquals(systemRole.name, retrievedRole?.name)
        assertEquals(systemRole.description, retrievedRole?.description)
        assertEquals(systemRole.systemRole, retrievedRole?.systemRole)
        assertTrue(retrievedRole?.systemRole == true)
    }

    @Test
    fun testRoleUsers() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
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

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/roles/${createdRole.uid}/users/${createdUser1.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val roleUsersDto = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/roles/${createdRole.uid}/users")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleUsersDto::class.java
        )

        assertNotNull(roleUsersDto)
        assertEquals(createdRole.uid, roleUsersDto.roleUid)

        assertNotNull(roleUsersDto.assignedUsers)
        assertEquals(1, roleUsersDto.assignedUsers.size)
        val assignedUser = roleUsersDto.assignedUsers.first()
        assertEquals(createdUser1.uid, assignedUser.uid)
        assertEquals(createdUser1.email, assignedUser.email)

        assertNotNull(roleUsersDto.availableUsers)
        assertTrue(roleUsersDto.availableUsers.isNotEmpty())
        val availableUser = roleUsersDto.availableUsers.find { it.uid == createdUser2.uid }
        assertNotNull(availableUser)
        assertEquals(createdUser2.email, availableUser?.email)
    }
    @Test
    fun testSearchRolesByRoleUid() {
        val roleDto1 = RoleDto(
            name = "Role One",
            accountUid = account.uid,
            disabled = false,
            description = "First role"
        )
        val roleDto2 = RoleDto(
            name = "Role Two",
            accountUid = account.uid,
            disabled = false,
            description = "Second role"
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
        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleExtendedDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleExtendedDto>>("/v1/roles/?searchTerm=" + createdRole1.uid)
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )

        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<RoleExtendedDto>
        assertTrue(items.isNotEmpty())
        assertTrue(items.all { it.uid == createdRole1.uid })
        assertTrue(items.any { it.name == createdRole1.name })
        assertFalse(items.any { it.name == createdRole2.name })
    }

    @Test
    fun testCreateRoleFromTemplate() {
        val templateDto = RoleTemplateDto(
            roleName = "Template Role",
            roleDescription = "Template Description",
            autoAssignToUsers = true,
            autoAssignToGroups = true
        )

        val createdTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        val roleFromTemplateDto = RoleDto(
            name = "Role From Template",
            accountUid = account.uid,
            disabled = false // it ignores all the fields, except name and accountUid
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/from-template/${createdTemplate.uid}", roleFromTemplateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertNotNull(createdRole)
        assertEquals(roleFromTemplateDto.name, createdRole.name)
        assertEquals(roleFromTemplateDto.accountUid, createdRole.accountUid)
        assertEquals(createdTemplate.autoAssignToUsers, createdRole.autoAssignToUsers)
        assertEquals(createdTemplate.autoAssignToGroups, createdRole.autoAssignToGroups)
        assertTrue(createdRole.autoAssignToUsers)
        assertTrue(createdRole.autoAssignToGroups)
        assertFalse(createdRole.autoUpgradePermissionList)
        assertFalse(createdRole.disabled)
        assertEquals(roleFromTemplateDto.autoUpgradePermissionList, createdRole.autoUpgradePermissionList)
        assertNotNull(createdRole.uid)
    }

    @Test
    fun testCreateRoleFromTemplateWithNonExistentTemplate() {
        val nonExistentTemplateUid = UUID.randomUUID()

        val roleFromTemplateDto = RoleDto(
            name = "Role From Template",
            accountUid = account.uid,
            disabled = false
        )

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.POST("/v1/roles/from-template/$nonExistentTemplateUid", roleFromTemplateDto)
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                RoleDto::class.java
            )
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
    }

    @Test
    fun testGetRoleWithTemplate() {
        val templateDto = RoleTemplateDto(
            roleName = "Template Role",
            roleDescription = "Template Description",
            autoAssignToUsers = false,
            autoAssignToGroups = false
        )

        val createdTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        val roleFromTemplateDto = RoleDto(
            name = "Role With Template",
            accountUid = account.uid,
            disabled = false
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/from-template/${createdTemplate.uid}", roleFromTemplateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val roleWithTemplate = client.toBlocking().retrieve(
            HttpRequest.GET<RoleWithTemplateDto>("/v1/roles/${createdRole.uid}/with-template")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleWithTemplateDto::class.java
        )

        assertNotNull(roleWithTemplate)
        assertEquals(createdRole.uid, roleWithTemplate.uid)
        assertEquals(createdRole.name, roleWithTemplate.name)
        assertNotNull(roleWithTemplate.roleTemplateUid)
        assertEquals(createdTemplate.uid, roleWithTemplate.roleTemplateUid)
        assertEquals(createdTemplate.roleName, roleWithTemplate.roleTemplateName)
    }

    @Test
    fun testGetRoleWithoutTemplate() {
        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        val roleWithTemplate = client.toBlocking().retrieve(
            HttpRequest.GET<RoleWithTemplateDto>("/v1/roles/${createdRole.uid}/with-template")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleWithTemplateDto::class.java
        )

        assertNotNull(roleWithTemplate)
        assertEquals(createdRole.uid, roleWithTemplate.uid)
        assertEquals(createdRole.name, roleWithTemplate.name)
        assertNull(roleWithTemplate.roleTemplateUid)
        assertNull(roleWithTemplate.roleTemplateName)
    }

    private fun createRootAdminTemplate(): RoleTemplateDto = client.toBlocking().retrieve(
        HttpRequest.POST(
            "/v1/role-templates/",
            RoleTemplateDto(roleName = RoleName.ROOT_ADMIN, roleDescription = "Root admin", systemRole = true)
        )
            .header("Content-Type", "application/json")
            .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
        RoleTemplateDto::class.java
    )

    @Test
    fun testCreateRoleFromRootAdminTemplateOutsideMeshLibIsRejected() {
        val template = createRootAdminTemplate()

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.POST(
                    "/v1/roles/from-template/${template.uid}",
                    RoleDto(name = RoleName.ROOT_ADMIN, accountUid = account.uid)
                )
                    .header("Content-Type", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                RoleDto::class.java
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        assertNull(runBlocking { roleRepository.findRoleByName(account.id, RoleName.ROOT_ADMIN) })
    }

    @Test
    fun testCreateRoleFromRootAdminTemplateInMeshLib() {
        val template = createRootAdminTemplate()
        val meshLib = runBlocking { accountRepository.findById(AccountService.DEFAULT_ACCOUNT_ID) }!!

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/roles/from-template/${template.uid}",
                RoleDto(name = RoleName.ROOT_ADMIN, accountUid = meshLib.uid)
            )
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        assertEquals(meshLib.uid, createdRole.accountUid)
    }
}
