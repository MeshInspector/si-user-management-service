package com.adalisk.services.service

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.Role
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.test.annotation.MockBean
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class GroupServiceTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    lateinit var groupService: GroupService

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var groupRepository: GroupRepository

    @Inject
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var userGroupRepository: UserGroupRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    private lateinit var account: Account

    @MockBean(AccessControlService::class)
    fun accessControlService(): AccessControlService = mock {
        onBlocking { canViewAccount(any()) } doReturn true
        onBlocking { canManageAccount(any()) } doReturn true
        onBlocking { canManageUsersInAccount(any()) } doReturn true
    }

    @BeforeEach
    fun setup() = runBlocking {
        userRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        userGroupRepository.deleteAll()
        groupRoleRepository.deleteAll()
        roleRepository.deleteAll()
        groupRepository.deleteAll()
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
    }

    @Test
    fun testCreateGroupAssignsAutoAssignToGroupsRoles() = runBlocking {
        val autoAssignRole = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Auto-Assign Role",
                accountId = account.id,
                autoAssignToGroups = true
            )
        )
        val regularRole = roleRepository.save(
            Role(
                uid = UUID.randomUUID(),
                name = "Regular Role",
                accountId = account.id,
                autoAssignToGroups = false
            )
        )

        val createdGroup = groupService.createGroup(
            GroupDto(name = "New Group", accountUid = account.uid)
        )

        val groupRoles = groupRoleRepository.findAllOrdered()

        assertEquals(1, groupRoles.size)

        val savedGroup = groupRepository.findByUid(createdGroup.uid!!)!!
        assertEquals(autoAssignRole.id, groupRoles[0].roleId)
        assertEquals(savedGroup.id, groupRoles[0].groupId)

        assertTrue(groupRoles.none { it.roleId == regularRole.id })
    }
}
