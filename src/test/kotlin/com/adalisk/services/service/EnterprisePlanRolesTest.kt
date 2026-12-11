package com.adalisk.services.service

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountBillingSnapshotMessage
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.RolePermission
import com.adalisk.services.entity.RoleTemplate
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.PermissionRepository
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class EnterprisePlanRolesTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }

        private const val DEFAULT_TEMPLATE = "Enterprise Default"
        private const val AUTO_ASSIGN_TEMPLATE = "Enterprise Auto Assign"
        private const val PLAIN_TEMPLATE = "Enterprise Plain"
        private const val MESH_ONLY_TEMPLATE = "Enterprise Mesh Only"
        private const val PRO_TEMPLATE = "Pro Default"
        private const val PRO_PLAN = "pro"
        private val ENTERPRISE_TEMPLATES = setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE, PLAIN_TEMPLATE, MESH_ONLY_TEMPLATE)
    }

    @Inject
    lateinit var accountBillingStateService: AccountBillingStateService

    @Inject
    lateinit var userService: UserService

    @Inject
    lateinit var accountService: AccountService

    @Inject
    lateinit var roleService: RoleService

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    private lateinit var account: Account
    private lateinit var owner: User
    private lateinit var member: User

    @BeforeEach
    fun setup(): Unit = runBlocking {
        cleanUp()
        roleTemplateRepository.save(enterpriseTemplate(DEFAULT_TEMPLATE, defaultRole = true))
        roleTemplateRepository.save(enterpriseTemplate(AUTO_ASSIGN_TEMPLATE, autoAssignToUsers = true))
        roleTemplateRepository.save(enterpriseTemplate(PLAIN_TEMPLATE))
        roleTemplateRepository.save(enterpriseTemplate(MESH_ONLY_TEMPLATE, defaultRole = true, appName = AppName.MESHINSPECTOR))

        val ownerDto = userService.createAccountWithUser(userDto("owner@example.com", null), AppName.SMILEINSPECTOR)
        account = accountRepository.findByUid(ownerDto.accountUid!!)!!
        owner = userRepository.findByUid(ownerDto.uid!!)!!
        member = userService.createUserInAccount(userDto("member@example.com", account.uid), account)
    }

    @AfterEach
    fun tearDown(): Unit = runBlocking { cleanUp() }

    private suspend fun cleanUp() {
        val templates = roleTemplateRepository.findAll().toList()
        val enterpriseTemplateIds = templates.filter { it.roleName in ENTERPRISE_TEMPLATES + PRO_TEMPLATE }.map { it.id }.toSet()
        val planTemplateIds = templates.filter { it.planCode != null }.map { it.id }.toSet()
        roleRepository.findAll().toList()
            .filter { it.accountId != AccountService.DEFAULT_ACCOUNT_ID || it.roleTemplateId in planTemplateIds }
            .forEach { role ->
                userRoleRepository.deleteByRoleId(role.id)
                rolePermissionRepository.deleteByRoleId(role.id)
                roleRepository.deleteById(role.id)
            }
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()
        enterpriseTemplateIds.forEach { roleTemplateRepository.deleteById(it) }
    }

    @Test
    fun newAccountDoesNotGetEnterpriseRoles() = runBlocking {
        assertTrue(roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES).isEmpty())
        assertTrue(assignedRoleNames(owner).intersect(ENTERPRISE_TEMPLATES).isEmpty())
    }

    @Test
    fun enterpriseSnapshotCreatesAndAssignsEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE, PLAIN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES))
        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(owner).intersect(ENTERPRISE_TEMPLATES))
        assertEquals(setOf(AUTO_ASSIGN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun repeatedEnterpriseSnapshotDoesNotDuplicateRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))
        accountBillingStateService.applySnapshot(snapshot("ENTERPRISE"))

        val enterpriseRoles = roleRepository.findAll().toList()
            .filter { it.accountId == account.id && it.name in ENTERPRISE_TEMPLATES }
        assertEquals(3, enterpriseRoles.size)
    }

    @Test
    fun repeatedEnterpriseSnapshotDoesNotRecreateDeletedRole() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))
        val plainRole = roleRepository.findRoleByName(account.id, PLAIN_TEMPLATE)!!
        rolePermissionRepository.deleteByRoleId(plainRole.id)
        roleRepository.deleteById(plainRole.id)

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun invitedUserOfEnterpriseAccountGetsOnlyAutoAssignableEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        val invited = userService.createUserInAccount(userDto("invited@example.com", account.uid), account)

        assertEquals(setOf(AUTO_ASSIGN_TEMPLATE), assignedRoleNames(invited).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun migrationMarksEnterpriseTemplates() = runBlocking {
        val enterpriseTemplateNames = roleTemplateRepository.findAll().toList()
            .filter { it.planCode == BillingPlan.PlanCode.ENTERPRISE }
            .map { it.roleName }
            .toSet() - ENTERPRISE_TEMPLATES
        assertEquals(
            setOf(RoleName.WEBHOOK_ADMINISTRATOR, RoleName.MANAGE_EXTERNAL_IDP, RoleName.REGION_ADMINISTRATOR),
            enterpriseTemplateNames,
        )
        listOf(RoleName.WEBHOOK_ADMINISTRATOR, RoleName.MANAGE_EXTERNAL_IDP, RoleName.REGION_ADMINISTRATOR)
            .forEach { assertTrue(roleTemplateRepository.findByRoleName(it)!!.defaultRole) { it } }
        val regionTemplate = roleTemplateRepository.findByRoleName(RoleName.REGION_ADMINISTRATOR)!!
        assertEquals(
            listOf(Permission.MANAGE_REGIONS),
            roleTemplateRepository.findPermissionsByRoleTemplateId(regionTemplate.id).map { it.code },
        )
        assertFalse(regionTemplate.clientEditable)
    }

    @Test
    fun accountOwnerRoleHoldersGetDefaultEnterpriseRolesOnSnapshot() = runBlocking {
        userRoleRepository.save(UserRole(userId = member.id, roleId = accountOwnerRole().id))

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(owner).intersect(ENTERPRISE_TEMPLATES))
        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun assigningAccountOwnerRoleGrantsDefaultEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        userService.assignRoleToUserIgnorePermissions(member.uid, accountOwnerRole().uid)

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun assigningAccountOwnerRoleByUidsGrantsDefaultEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        userService.assignRolesByUids(member.uid, listOf(accountOwnerRole().uid))

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun assigningOtherRoleDoesNotGrantDefaultEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))
        val plainRole = roleRepository.findRoleByName(account.id, PLAIN_TEMPLATE)!!

        userService.assignRoleToUserIgnorePermissions(member.uid, plainRole.uid)

        assertEquals(setOf(AUTO_ASSIGN_TEMPLATE, PLAIN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun ownerChangeGrantsDefaultEnterpriseRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        accountService.updateAccount(
            account.uid,
            AccountDto(accountName = account.accountName, ownerUid = member.uid, appName = account.appName),
        )

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun manuallyCreatedEnterpriseRoleSurvivesNonEnterpriseSnapshots() = runBlocking {
        val template = roleTemplateRepository.findByRoleName(PLAIN_TEMPLATE)!!
        roleService.createFromTemplateUidForAccount(template.uid, account.id)

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))

        assertEquals(setOf(PLAIN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun repeatedNonEnterpriseSnapshotAfterLeavingDoesNotTouchManualRoles() = runBlocking {
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))
        val template = roleTemplateRepository.findByRoleName(PLAIN_TEMPLATE)!!
        roleService.createFromTemplateUidForAccount(template.uid, account.id)

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))

        assertEquals(setOf(PLAIN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun planChangeDeletesRolesOfOtherPlansAndCreatesRolesOfNewPlan() = runBlocking {
        roleTemplateRepository.save(enterpriseTemplate(PRO_TEMPLATE, defaultRole = true).copy(planCode = PRO_PLAN))
        val rolesBefore = roleNamesInAccount()

        accountBillingStateService.applySnapshot(snapshot(PRO_PLAN))
        assertEquals(rolesBefore + PRO_TEMPLATE, roleNamesInAccount())
        assertTrue(PRO_TEMPLATE in assignedRoleNames(owner))

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))
        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE, PLAIN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES + PRO_TEMPLATE))
        assertTrue(roleNamesInAccount().containsAll(rolesBefore))
        assertFalse(PRO_TEMPLATE in assignedRoleNames(owner))
    }

    @Test
    fun enterpriseRolesAreKeptInMeshLibAccount() = runBlocking {
        val meshLib = accountRepository.findById(AccountService.DEFAULT_ACCOUNT_ID)!!
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE, meshLib.uid))
        val enterpriseRoles = roleNamesIn(meshLib.id).intersect(ENTERPRISE_TEMPLATES)

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO, meshLib.uid))

        assertEquals(ENTERPRISE_TEMPLATES, enterpriseRoles)
        assertEquals(enterpriseRoles, roleNamesIn(meshLib.id).intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun enterpriseRolesAreKeptInAccountWithRootAdmin() = runBlocking {
        val rootRole = roleRepository.save(Role(uid = UUID.randomUUID(), name = "Root In Account", accountId = account.id))
        rolePermissionRepository.save(
            RolePermission(roleId = rootRole.id, permissionId = permissionRepository.findByCode(Permission.ROOT_ADMIN).id)
        )
        userRoleRepository.save(UserRole(userId = member.id, roleId = rootRole.id))
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))

        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE), assignedRoleNames(owner).intersect(ENTERPRISE_TEMPLATES))
        assertEquals(setOf(DEFAULT_TEMPLATE, AUTO_ASSIGN_TEMPLATE, PLAIN_TEMPLATE), roleNamesInAccount().intersect(ENTERPRISE_TEMPLATES))
    }

    @Test
    fun leavingEnterpriseDeletesEnterpriseRolesAndAssignments() = runBlocking {
        val rolesBefore = roleNamesInAccount()
        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.ENTERPRISE))

        accountBillingStateService.applySnapshot(snapshot(BillingPlan.PlanCode.PAY_AS_YOU_GO))

        assertEquals(rolesBefore, roleNamesInAccount())
        assertTrue(assignedRoleNames(owner).intersect(ENTERPRISE_TEMPLATES).isEmpty())
        assertTrue(assignedRoleNames(member).intersect(ENTERPRISE_TEMPLATES).isEmpty())
        assertFalse(roleNamesInAccount().isEmpty())
    }

    private fun enterpriseTemplate(
        name: String,
        defaultRole: Boolean = false,
        autoAssignToUsers: Boolean = false,
        appName: AppName? = null,
    ) = RoleTemplate(
        uid = UUID.randomUUID(),
        roleName = name,
        defaultRole = defaultRole,
        autoAssignToUsers = autoAssignToUsers,
        appName = appName,
        planCode = BillingPlan.PlanCode.ENTERPRISE,
    )

    private fun snapshot(planCode: String, accountUid: UUID = account.uid) = AccountBillingSnapshotMessage(
        accountUid = accountUid,
        planCode = planCode,
        planName = planCode,
        planExpiryDate = null,
        billingPlanStatus = BillingPlanStatus.ACTIVE,
        accessStatus = AccessStatus.ACTIVE,
        canPerformBillableOperations = true,
        balanceSnapshot = BigDecimal.ZERO,
        updatedAt = OffsetDateTime.now(),
    )

    private fun userDto(email: String, accountUid: UUID?) = UserDto(
        uid = UUID.randomUUID(),
        firstName = "Test",
        lastName = "User",
        email = email,
        accountUid = accountUid,
        username = email,
    )

    private suspend fun accountOwnerRole(): Role = roleRepository.findRoleByName(account.id, RoleName.ACCOUNT_OWNER)!!

    private suspend fun roleNamesInAccount(): Set<String> = roleNamesIn(account.id)

    private suspend fun roleNamesIn(accountId: Long): Set<String> =
        roleRepository.findAll().toList().filter { it.accountId == accountId }.map { it.name }.toSet()

    private suspend fun assignedRoleNames(user: User): Set<String> {
        val roleIds = userRoleRepository.findAll().toList().filter { it.userId == user.id }.map { it.roleId }.toSet()
        return roleRepository.findAll().toList().filter { it.id in roleIds }.map { it.name }.toSet()
    }
}
