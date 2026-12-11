package com.adalisk.services.service

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.RoleTemplate
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class RoleTemplateAppNameTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }

        private const val SHARED_TEMPLATE_NAME = "Shared Test Template"
    }

    @Inject
    lateinit var accountService: AccountService

    @Inject
    lateinit var userService: UserService

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @BeforeEach
    @AfterEach
    fun cleanUp(): Unit = runBlocking {
        userRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        roleRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()
        roleTemplateRepository.findByRoleName(SHARED_TEMPLATE_NAME)?.let { roleTemplateRepository.delete(it) }
    }

    @Test
    fun testExistingTemplatesAreMarkedAsSmileInspector() = runBlocking {
        val templates = roleTemplateRepository.findAll().toList()

        assertTrue(templates.isNotEmpty())
        assertTrue(templates.all { it.appName == AppName.SMILEINSPECTOR }) {
            "Templates not marked as SMILEINSPECTOR: ${templates.filter { it.appName != AppName.SMILEINSPECTOR }.map { it.roleName }}"
        }
    }

    @Test
    fun testSmileInspectorAccountGetsSmileInspectorDefaultRoles() = runBlocking {
        val account = accountService.createAccount(accountDto(AppName.SMILEINSPECTOR))

        val roleNames = roleNamesInAccount(account.id)
        assertTrue(roleNames.containsAll(listOf(RoleName.TECHNICIAN, RoleName.ACCOUNT_ADMIN, RoleName.ACCOUNT_OWNER))) {
            "Roles: $roleNames"
        }
    }

    @Test
    fun testMeshInspectorAccountGetsNoSmileInspectorDefaultRoles() = runBlocking {
        val account = accountService.createAccount(accountDto(AppName.MESHINSPECTOR))

        assertEquals(emptySet<String>(), roleNamesInAccount(account.id))
    }

    @Test
    fun testTemplateWithoutAppNameIsInstantiatedForEveryApp() = runBlocking {
        roleTemplateRepository.save(
            RoleTemplate(uid = UUID.randomUUID(), roleName = SHARED_TEMPLATE_NAME, defaultRole = true, appName = null)
        )

        val meshAccount = accountService.createAccount(accountDto(AppName.MESHINSPECTOR))
        val smileAccount = accountService.createAccount(accountDto(AppName.SMILEINSPECTOR))

        assertEquals(setOf(SHARED_TEMPLATE_NAME), roleNamesInAccount(meshAccount.id))
        assertTrue(roleNamesInAccount(smileAccount.id).contains(SHARED_TEMPLATE_NAME))
    }

    @Test
    fun testOwnerOfNewAccountGetsDefaultRolesOnlyOfItsApp() = runBlocking {
        val smileOwner = userService.createAccountWithUser(userDto("smile.owner@example.com"), AppName.SMILEINSPECTOR)
        val meshOwner = userService.createAccountWithUser(userDto("mesh.owner@example.com"), AppName.MESHINSPECTOR)

        assertTrue(assignedRoleNames(smileOwner.uid!!).containsAll(listOf(RoleName.TECHNICIAN, RoleName.ACCOUNT_OWNER)))
        assertEquals(emptySet<String>(), assignedRoleNames(meshOwner.uid!!))
    }

    @Test
    fun testDefaultRolesFromAnotherAppAreNotAssignedToOwner() = runBlocking {
        val account = accountService.createAccount(accountDto(AppName.SMILEINSPECTOR))
        account.appName = AppName.MESHINSPECTOR
        accountRepository.update(account)

        val owner = userService.createUserInAccount(userDto("switched.owner@example.com"), account)

        assertEquals(emptySet<String>(), assignedRoleNames(owner.uid))
    }

    private fun accountDto(appName: AppName) = AccountDto(accountName = "$appName account", appName = appName)

    private fun userDto(email: String) = UserDto(
        uid = UUID.randomUUID(),
        firstName = "Test",
        lastName = "Owner",
        email = email,
        accountUid = null,
        username = email,
    )

    private suspend fun roleNamesInAccount(accountId: Long): Set<String> =
        roleRepository.findAll().toList().filter { it.accountId == accountId }.map { it.name }.toSet()

    private suspend fun assignedRoleNames(userUid: UUID): Set<String> {
        val user = userRepository.findByUid(userUid)!!
        val roleIds = userRoleRepository.findAll().toList().filter { it.userId == user.id }.map { it.roleId }.toSet()
        return roleRepository.findAll().toList().filter { it.id in roleIds }.map { it.name }.toSet()
    }
}
