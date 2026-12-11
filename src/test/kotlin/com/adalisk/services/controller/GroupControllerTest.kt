package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.GroupRolesDto
import com.adalisk.services.dto.GroupStatusUpdateDto
import com.adalisk.services.dto.GroupUidsRequestDto
import com.adalisk.services.dto.GroupsListResponse
import com.adalisk.services.dto.GroupUsersDto
import com.adalisk.services.dto.GroupsWithRolesListDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.utils.UserGeneratorForSecurityPass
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
class GroupControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    private lateinit var userGroupRepository: UserGroupRepository

    @Inject
    private lateinit var userRoleRepository: UserRoleRepository

    @Inject
    private lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    lateinit var account: Account

    lateinit var groupDto: GroupDto

    lateinit var adminRole: Role

    @BeforeEach
    fun clearDatabase() {
        runBlocking {
            userRoleRepository.deleteAll()
            userGroupRepository.deleteAll()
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
            adminRole = Role(
                id = 1L,
                uid = UUID.randomUUID(),
                name = RoleName.ROOT_ADMIN,
                accountId = 1L,
                systemRole = true
            )
            roleRepository.save(adminRole)
            userGeneratorForSecurityPass.createUserWithAdminPermissions(account)

            groupDto = GroupDto(
                name = "Test Group for Get",
                accountUid = account.uid,
                disabled = false
            )
        }
    }

    @Test
    fun testGetGroupsList() {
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

        val groupsWithRolesList = client.toBlocking().retrieve(
            HttpRequest.GET<GroupsWithRolesListDto>("/v1/groups/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupsWithRolesListDto::class.java
        )
        val groups = groupsWithRolesList.groups

        assertNotNull(groups)
        assertTrue(groups.isNotEmpty())
        assertEquals(2, groups.size)

        val createdNames = setOf(createdGroup1.name, createdGroup2.name)
        val retrievedNames = groups.map { it.name }.toSet()

        assertTrue(retrievedNames.containsAll(createdNames)) {
            "Retrieved groups do not contain all created groups. Created: $createdNames, Retrieved: $retrievedNames"
        }
    }

    @Test
    fun testGetGroupsByUids() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val response = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/by-uids", GroupUidsRequestDto(listOf(createdGroup.uid!!, UUID.randomUUID())))
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupsListResponse::class.java
        )

        assertEquals(1, response.items.size)
        assertEquals(createdGroup.uid, response.items[0].uid)
        assertEquals(groupDto.name, response.items[0].name)
        assertEquals(account.uid, response.items[0].accountUid)
    }

    @Test
    fun testCreateGroup() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(createdGroup)
        assertEquals(groupDto.name, createdGroup.name)
        assertEquals(groupDto.accountUid, createdGroup.accountUid)
        assertEquals(groupDto.disabled, createdGroup.disabled)
        assertNotNull(createdGroup.uid)
    }

    @Test
    fun testGetGroupByUid() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val retrievedGroup = client.toBlocking().retrieve(
            HttpRequest.GET<GroupDto>("/v1/groups/${createdGroup.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(retrievedGroup)
        assertEquals(createdGroup.uid, retrievedGroup.uid)
        assertEquals(createdGroup.name, retrievedGroup.name)
        assertEquals(createdGroup.accountUid, retrievedGroup.accountUid)
        assertEquals(createdGroup.disabled, retrievedGroup.disabled)
    }

    @Test
    fun testUpdateGroup() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val updatedGroupDto = GroupDto(
            name = "Updated Test Group",
            accountUid = account.uid,
            disabled = false,
            uid = createdGroup.uid
        )

        val updatedGroup = client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/groups/${createdGroup.uid}", updatedGroupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(updatedGroup)
        assertEquals(createdGroup.uid, updatedGroup.uid)
        assertEquals(updatedGroupDto.name, updatedGroup.name)
        assertEquals(updatedGroupDto.accountUid, updatedGroup.accountUid)
        assertEquals(updatedGroupDto.disabled, updatedGroup.disabled)
    }

    @Test
    fun testDeleteGroup() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/groups/${createdGroup.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<GroupDto>("/v1/groups/${createdGroup.uid}")
                    .header("Accept", "application/json")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
                GroupDto::class.java
            )
        }
    }

    @Test
    fun testAssignAndUnassignRoleFromGroup() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val roleDto = RoleDto(
            name = "Test Role for Unassignment",
            accountUid = account.uid,
            disabled = false
        )

        val createdRole = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/roles/", roleDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            RoleDto::class.java
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/groups/${createdGroup.uid}/roles/${createdRole.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        var groupsWithRolesList = client.toBlocking().retrieve(
            HttpRequest.GET<GroupsWithRolesListDto>("/v1/groups/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupsWithRolesListDto::class.java
        )

        var group = groupsWithRolesList.groups.find { it.uid == createdGroup.uid.toString() }
        assertNotNull(group)
        assertNotNull(group?.roles)
        assertTrue(group?.roles?.contains(createdRole.name) == true)

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.DELETE<Any>("/v1/groups/${createdGroup.uid}/roles/${createdRole.uid}")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        groupsWithRolesList = client.toBlocking().retrieve(
            HttpRequest.GET<GroupsWithRolesListDto>("/v1/groups/")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupsWithRolesListDto::class.java
        )

        group = groupsWithRolesList.groups.find { it.uid == createdGroup.uid.toString() }
        assertNotNull(group)
        assertNotNull(group?.roles)
        assertTrue(group?.roles?.contains(createdRole.name) != true)
    }

    @Test
    fun testDisableGroup() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(createdGroup)
        assertEquals(false, createdGroup.disabled)

        val statusUpdateDto = GroupStatusUpdateDto(enabled = false)
        val disabledGroup = client.toBlocking().retrieve(
            HttpRequest.PATCH("/v1/groups/${createdGroup.uid}", statusUpdateDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(disabledGroup)
        assertEquals(createdGroup.uid, disabledGroup.uid)
        assertEquals(createdGroup.name, disabledGroup.name)
        assertEquals(createdGroup.accountUid, disabledGroup.accountUid)
        assertEquals(true, disabledGroup.disabled)

        // Verify that the group is still disabled when retrieved
        val retrievedGroup = client.toBlocking().retrieve(
            HttpRequest.GET<GroupDto>("/v1/groups/${createdGroup.uid}")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        assertNotNull(retrievedGroup)
        assertEquals(true, retrievedGroup.disabled)
    }

    @Test
    fun testGetGroupUsers() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
        )

        val userDto1 = UserDto(
            firstName = "Test",
            lastName = "User1",
            email = "test.user1@example.com",
            accountUid = account.uid,
            disabled = false,
            uid = UUID.randomUUID(),
            username = "testuser1"
        )

        val userDto2 = UserDto(
            firstName = "Test",
            lastName = "User2",
            email = "test.user2@example.com",
            accountUid = account.uid,
            disabled = false,
            uid = UUID.randomUUID(),
            username = "testuser2"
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
            HttpRequest.POST<Any>("/v1/users/${createdUser1.uid}/groups/${createdGroup.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/users/${createdUser2.uid}/groups/${createdGroup.uid}", "")
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val groupUsersDto = client.toBlocking().retrieve(
            HttpRequest.GET<GroupUsersDto>("/v1/groups/${createdGroup.uid}/users")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupUsersDto::class.java
        )

        assertNotNull(groupUsersDto)
        assertEquals(2, groupUsersDto.assignedUsers.size)

        val userEmails = groupUsersDto.assignedUsers.map { it.email }.toSet()
        val expectedUserEmails = setOf(createdUser1.email, createdUser2.email)

        assertTrue(userEmails.containsAll(expectedUserEmails)) {
            "Retrieved users do not contain all assigned users. Expected: $expectedUserEmails, Got: $userEmails"
        }
    }

    @Test
    fun testGetGroupRoles() {
        val createdGroup = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/groups/", groupDto)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupDto::class.java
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
            HttpRequest.POST<Any>("/v1/groups/${createdGroup.uid}/roles/${createdRole1.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        client.toBlocking().exchange<Any, Any>(
            HttpRequest.POST<Any>("/v1/groups/${createdGroup.uid}/roles/${createdRole2.uid}", null)
                .header("Content-Type", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt())
        )

        val groupRolesDto = client.toBlocking().retrieve(
            HttpRequest.GET<GroupRolesDto>("/v1/groups/${createdGroup.uid}/roles")
                .header("Accept", "application/json")
                .bearerAuth(userGeneratorForSecurityPass.generateTestJwt()),
            GroupRolesDto::class.java
        )

        assertNotNull(groupRolesDto)
        assertEquals(2, groupRolesDto.assignedRoles.size)

        val roleNames = groupRolesDto.assignedRoles.map { it.name }.toSet()
        val expectedRoleNames = setOf(createdRole1.name, createdRole2.name)

        assertTrue(roleNames.containsAll(expectedRoleNames)) {
            "Retrieved roles do not contain all assigned roles. Expected: $expectedRoleNames, Got: $roleNames"
        }
    }
}
