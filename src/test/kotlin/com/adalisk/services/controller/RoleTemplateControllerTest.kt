package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.dto.RoleTemplateDto
import com.adalisk.services.dto.RoleTemplatePermissionsDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.RoleTemplate
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplatePermissionRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.RoleService
import com.adalisk.services.utils.UserGeneratorForSecurityPass
import io.micronaut.core.type.Argument
import io.micronaut.http.HttpRequest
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
class RoleTemplateControllerTest {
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
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var roleTemplatePermissionRepository: RoleTemplatePermissionRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var roleService: RoleService

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var account: Account

    lateinit var templateDto: RoleTemplateDto

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            roleTemplatePermissionRepository.deleteAll()
            roleTemplateRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            userRoleRepository.deleteAll()
            permissionRepository.deleteAll()
            roleRepository.deleteAll()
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

            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)

            templateDto = RoleTemplateDto(
                roleName = "Test Template",
                roleDescription = "Test Template Description",
                autoAssignToUsers = false,
                autoAssignToGroups = false,
                autoUpgradePermissionList = false,
                systemRole = false,
                disabled = false
            )
        }
    }

    @Test
    fun testCreatedRoleInheritsTemplatePriority() {
        val createdRole = runBlocking {
            val template = roleTemplateRepository.save(
                RoleTemplate(
                    uid = UUID.randomUUID(),
                    roleName = "Prioritized Template",
                    priority = 950,
                )
            )
            roleService.createFromTemplateUidForAccount(template.uid, account.id)
        }

        val savedRole = runBlocking { roleRepository.findByUid(createdRole.uid!!)!! }
        assertEquals(950, savedRole.priority)
    }

    @Test
    fun testListTemplates() {
        val dto1 = templateDto.copy(roleName = "Template 1")
        val dto2 = templateDto.copy(roleName = "Template 2", autoAssignToUsers = true, autoAssignToGroups = true)

        val created1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", dto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )
        val created2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", dto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        val argument = Argument.of(
            PaginatedResponse::class.java,
            RoleTemplateDto::class.java
        )

        val resp = client.toBlocking().retrieve(
            HttpRequest.GET<PaginatedResponse<RoleTemplateDto>>("/v1/role-templates/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            argument
        )
        @Suppress("UNCHECKED_CAST")
        val items = resp.items as List<RoleTemplateDto>
        assertNotNull(resp)
        assertTrue(resp.items.isNotEmpty())
        val names = items.map { it.roleName }.toSet()
        assertTrue(names.containsAll(setOf(created1.roleName, created2.roleName)))
    }

    @Test
    fun testCreateTemplate() {
        val created = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        assertNotNull(created)
        assertEquals(templateDto.roleName, created.roleName)
        assertEquals(templateDto.roleDescription, created.roleDescription)
        assertEquals(templateDto.autoAssignToUsers, created.autoAssignToUsers)
        assertEquals(templateDto.autoAssignToGroups, created.autoAssignToGroups)
        assertEquals(templateDto.autoUpgradePermissionList, created.autoUpgradePermissionList)
        assertEquals(templateDto.systemRole, created.systemRole)
        assertEquals(templateDto.disabled, created.disabled)
        assertNotNull(created.uid)
    }

    @Test
    fun testGetByUid() {
        val created = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        val retrieved = client.toBlocking().retrieve(
            HttpRequest.GET<RoleTemplateDto>("/v1/role-templates/${created.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        assertNotNull(retrieved)
        assertEquals(created.uid, retrieved.uid)
        assertEquals(created.roleName, retrieved.roleName)
        assertEquals(created.roleDescription, retrieved.roleDescription)
        assertEquals(created.autoAssignToUsers, retrieved.autoAssignToUsers)
        assertEquals(created.autoAssignToGroups, retrieved.autoAssignToGroups)
        assertEquals(created.autoUpgradePermissionList, retrieved.autoUpgradePermissionList)
        assertEquals(created.systemRole, retrieved.systemRole)
        assertEquals(created.disabled, retrieved.disabled)
    }

    @Test
    fun testUpdateTemplate() {
        val created = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        val updatedDto = templateDto.copy(
            roleName = "Updated Template",
            roleDescription = "Updated",
            autoAssignToUsers = true,
            autoAssignToGroups = true,
            autoUpgradePermissionList = true,
            systemRole = true,
            disabled = true,
            uid = created.uid
        )

        val updated = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/role-templates/${created.uid}", updatedDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        assertNotNull(updated)
        assertEquals(created.uid, updated.uid)
        assertEquals(updatedDto.roleName, updated.roleName)
        assertEquals(updatedDto.roleDescription, updated.roleDescription)
        assertEquals(updatedDto.autoAssignToUsers, updated.autoAssignToUsers)
        assertEquals(updatedDto.autoAssignToGroups, updated.autoAssignToGroups)
        assertEquals(updatedDto.autoUpgradePermissionList, updated.autoUpgradePermissionList)
        assertEquals(updatedDto.systemRole, updated.systemRole)
        assertEquals(updatedDto.disabled, updated.disabled)
    }

    @Test
    fun testDeleteTemplate() {
        val created = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/role-templates/${created.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<RoleTemplateDto>("/v1/role-templates/${created.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                RoleTemplateDto::class.java
            )
        }
    }

    @Test
    fun testAssignAndUnassignPermission() {
        val createdTemplate = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/role-templates/", templateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplateDto::class.java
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

        var permissions = client.toBlocking().retrieve(
            HttpRequest.GET<RoleTemplatePermissionsDto>("/v1/role-templates/${createdTemplate.uid}/permissions")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplatePermissionsDto::class.java
        )

        assertNotNull(permissions)
        assertTrue(permissions.assignedPermissions.isEmpty())
        assertTrue(permissions.availablePermissions.any { it.uid == createdPermission.uid })

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/role-templates/${createdTemplate.uid}/permissions/${createdPermission.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        permissions = client.toBlocking().retrieve(
            HttpRequest.GET<RoleTemplatePermissionsDto>("/v1/role-templates/${createdTemplate.uid}/permissions")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplatePermissionsDto::class.java
        )

        assertTrue(permissions.assignedPermissions.any { it.uid == createdPermission.uid })
        assertTrue(permissions.availablePermissions.none { it.uid == createdPermission.uid })

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/role-templates/${createdTemplate.uid}/permissions/${createdPermission.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        permissions = client.toBlocking().retrieve(
            HttpRequest.GET<RoleTemplatePermissionsDto>("/v1/role-templates/${createdTemplate.uid}/permissions")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleTemplatePermissionsDto::class.java
        )

        assertTrue(permissions.assignedPermissions.none { it.uid == createdPermission.uid })
        assertTrue(permissions.availablePermissions.any { it.uid == createdPermission.uid })
    }
}