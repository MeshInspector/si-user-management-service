package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.PermissionDto
import com.adalisk.services.dto.PermissionStatusUpdateDto
import com.adalisk.services.dto.PermissionsListDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Permission
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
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
class PermissionControllerTest {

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
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var userRepository: UserRepository

    lateinit var permissionDto: PermissionDto

    lateinit var account: Account

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            groupRoleRepository.deleteAll()
            groupRepository.deleteAll()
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

            permissionDto = PermissionDto(
                name = "Test Permission",
                code = "TEST_PERMISSION",
                description = "Test Permission Description",
                disabled = false
            )
        }

    }

    @Test
    fun testGetPermissionsList() {
        val permissionDto1 = PermissionDto(
            name = "Test Permission 1",
            code = "TEST_PERMISSION_1",
            description = "Test Permission 1 Description",
            disabled = false
        )

        val permissionDto2 = PermissionDto(
            name = "Test Permission 2",
            code = "TEST_PERMISSION_2",
            description = "Test Permission 2 Description",
            disabled = false
        )

        val createdPermission1 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto1)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )
        val createdPermission2 = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto2)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        val permissions = client.toBlocking().retrieve(
            HttpRequest.GET<PermissionsListDto>("/v1/permissions/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionsListDto::class.java
        ).permissions

        assertNotNull(permissions)
        assertTrue(permissions.isNotEmpty())

        val createdCodes = setOf(createdPermission1.code, createdPermission2.code)
        val retrievedCodes = permissions.map { it.code }.toSet()

        assertTrue(retrievedCodes.containsAll(createdCodes)) {
            "Retrieved permissions do not contain all created permissions. Created: $createdCodes, Retrieved: $retrievedCodes"
        }
    }

    @Test
    fun testCreatePermission() {
        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        assertNotNull(createdPermission)
        assertEquals(permissionDto.name, createdPermission.name)
        assertEquals(permissionDto.code, createdPermission.code)
        assertEquals(permissionDto.description, createdPermission.description)
        assertEquals(permissionDto.disabled, createdPermission.disabled)
        assertNotNull(createdPermission.uid)
    }

    @Test
    fun testGetPermissionByUid() {
        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        val retrievedPermission = client.toBlocking().retrieve(
            HttpRequest.GET<PermissionDto>("/v1/permissions/${createdPermission.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        assertNotNull(retrievedPermission)
        assertEquals(createdPermission.uid, retrievedPermission.uid)
        assertEquals(createdPermission.name, retrievedPermission.name)
        assertEquals(createdPermission.code, retrievedPermission.code)
        assertEquals(createdPermission.description, retrievedPermission.description)
        assertEquals(createdPermission.disabled, retrievedPermission.disabled)
    }

    @Test
    fun testUpdatePermission() {
        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        val updatedPermissionDto = PermissionDto(
            name = "Updated Test Permission",
            code = "UPDATED_TEST_PERMISSION",
            description = "Updated Test Permission Description",
            disabled = false,
            uid = createdPermission.uid
        )

        val updatedPermission = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/permissions/${createdPermission.uid}", updatedPermissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        assertNotNull(updatedPermission)
        assertEquals(createdPermission.uid, updatedPermission.uid)
        assertEquals(updatedPermissionDto.name, updatedPermission.name)
        assertEquals(updatedPermissionDto.code, updatedPermission.code)
        assertEquals(updatedPermissionDto.description, updatedPermission.description)
        assertEquals(updatedPermissionDto.disabled, updatedPermission.disabled)
    }

    @Test
    fun testDeletePermission() {
        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/permissions/${createdPermission.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<PermissionDto>("/v1/permissions/${createdPermission.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                PermissionDto::class.java
            )
        }
    }

    @Test
    fun testDisablePermission() {
        val createdPermission = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/permissions/", permissionDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        val statusUpdateDto = PermissionStatusUpdateDto(enabled = false)
        val disabledPermission = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/permissions/${createdPermission.uid}", statusUpdateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            PermissionDto::class.java
        )

        assertNotNull(disabledPermission)
        assertEquals(createdPermission.uid, disabledPermission.uid)
        assertEquals(createdPermission.name, disabledPermission.name)
        assertEquals(createdPermission.code, disabledPermission.code)
        assertEquals(createdPermission.description, disabledPermission.description)
        assertEquals(true, disabledPermission.disabled)
    }

    @Test
    fun testSystemPermissionOperations() {
        val systemPermission = runBlocking {
            permissionRepository.save(
                Permission(
                    uid = UUID.randomUUID(),
                    name = "System Permission",
                    code = "SYSTEM_PERMISSION",
                    description = "System Permission Description",
                    disabled = false,
                    systemPermission = true
                )
            )
        }

        // Try to update the system permission
        val updatedPermissionDto = PermissionDto(
            name = "Updated System Permission",
            code = "UPDATED_SYSTEM_PERMISSION",
            description = "Updated System Permission Description",
            disabled = false,
            uid = systemPermission.uid
        )
        var exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PUT("/v1/permissions/${systemPermission.uid}", updatedPermissionDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        var errorBody = exception.response.getBody(String::class.java).orElse(null)

        assertTrue(errorBody.contains("Cannot update system permission"))

        // Try to disable the system permission
        val statusUpdateDto = PermissionStatusUpdateDto(enabled = false)
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.PATCH("/v1/permissions/${systemPermission.uid}", statusUpdateDto)
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot change status of system permission"))

        // Try to delete the system permission
        exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE("/v1/permissions/${systemPermission.uid}", "")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                Argument.of(String::class.java)
            )
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        errorBody = exception.response.getBody(String::class.java).orElse(null)
        assertTrue(errorBody.contains("Cannot delete system permission"))

        // Verify that the system permission still exists in the database
        val retrievedPermission = runBlocking {
            permissionRepository.findByUid(systemPermission.uid)
        }
        assertNotNull(retrievedPermission)
        assertEquals(systemPermission.uid, retrievedPermission?.uid)
        assertEquals(systemPermission.name, retrievedPermission?.name)
        assertEquals(systemPermission.code, retrievedPermission?.code)
        assertEquals(systemPermission.description, retrievedPermission?.description)
        assertEquals(systemPermission.systemPermission, retrievedPermission?.systemPermission)
        assertTrue(retrievedPermission?.systemPermission == true)
    }
}
