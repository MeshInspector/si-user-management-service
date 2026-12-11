package com.adalisk.services.controller

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountLimitsOverrideRequestDto
import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AccountStatusUpdateDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.MoveUserToAccountDto
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.dto.UserStatusUpdateDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountHierarchy
import com.adalisk.services.entity.Group
import com.adalisk.services.entity.Role
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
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
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class RegionRestrictedAccessTest {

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
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    private lateinit var rootAccount: Account
    private lateinit var usAccount: Account
    private lateinit var euAccount: Account
    private lateinit var unrestrictedRoot: User
    private lateinit var restrictedRoot: User
    private lateinit var usUser: User
    private lateinit var euUser: User
    private lateinit var usRole: Role
    private lateinit var euRole: Role
    private lateinit var usGroup: Group
    private lateinit var euGroup: Group

    @BeforeEach
    fun clearDatabase() = runBlocking {
        accountHierarchyRepository.deleteAll()
        userGroupRepository.deleteAll()
        userRoleRepository.deleteAll()
        groupRoleRepository.deleteAll()
        groupRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        roleRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        rootAccount = saveAccount("Root Admin Account", AccountRegion.OTHER)
        usAccount = saveAccount("Us Customer", AccountRegion.US)
        euAccount = saveAccount("Eu Customer", AccountRegion.EUROPE)

        unrestrictedRoot = userGeneratorForSecurityPass.createUserWithAdminPermissions(rootAccount)
        restrictedRoot = userGeneratorForSecurityPass.createRootAdmin(
            rootAccount, UUID.randomUUID(), "restricted@example.com", regionRestrictedAccess = true,
        )
        usUser = userGeneratorForSecurityPass.createUserWithPermission(
            usAccount, UUID.randomUUID(), "us.user@example.com", Permission.CASES_READ,
        )
        euUser = userGeneratorForSecurityPass.createUserWithPermission(
            euAccount, UUID.randomUUID(), "eu.user@example.com", Permission.CASES_READ,
        )
        accountRepository.update(usAccount.copy(accountOwnerId = usUser.id))
        accountRepository.update(euAccount.copy(accountOwnerId = euUser.id))
        usRole = saveRole(usAccount, "Us role")
        euRole = saveRole(euAccount, "Eu role")
        usGroup = groupRepository.save(Group(uid = UUID.randomUUID(), name = "Us group", accountId = usAccount.id))
        euGroup = groupRepository.save(Group(uid = UUID.randomUUID(), name = "Eu group", accountId = euAccount.id))
        Unit
    }

    private suspend fun saveAccount(name: String, region: AccountRegion): Account =
        accountRepository.save(
            Account(
                uid = UUID.randomUUID(),
                accountName = name,
                accountOwnerId = DEFAULT_ACCOUNT_OWNER_ID,
                appName = AppName.SMILEINSPECTOR,
                region = region,
            )
        )

    private suspend fun saveRole(account: Account, name: String): Role =
        roleRepository.save(
            Role(uid = UUID.randomUUID(), name = name, accountId = account.id, disabled = false, description = name)
        )

    private fun jwtOf(user: User) = userGeneratorForSecurityPass.generateTestJwt(sub = user.uid.toString())

    private fun statusOf(request: MutableHttpRequest<*>, caller: User): HttpStatus =
        try {
            client.toBlocking().exchange(request.bearerAuth(jwtOf(caller)), String::class.java).status
        } catch (e: HttpClientResponseException) {
            e.status
        }

    private fun assertForbidden(request: MutableHttpRequest<*>, caller: User = restrictedRoot) =
        assertEquals(HttpStatus.FORBIDDEN, statusOf(request, caller), "${request.method} ${request.path}")

    private fun assertSuccess(request: MutableHttpRequest<*>, caller: User) {
        val status = statusOf(request, caller)
        assertTrue(status.code in 200..299, "${request.method} ${request.path} returned $status")
    }

    private fun accountUpdate(account: Account, owner: User, region: String? = null) =
        AccountDto(accountName = account.accountName, appName = account.appName, ownerUid = owner.uid, region = region)

    @Test
    fun restrictedRootCannotReadUsAccount() {
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}"))
        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${euAccount.uid}"), restrictedRoot)
    }

    @Test
    fun restrictedRootCannotUpdateDeleteOrDisableUsAccount() {
        assertForbidden(HttpRequest.PUT("/v1/accounts/${usAccount.uid}", accountUpdate(usAccount, usUser)))
        assertForbidden(HttpRequest.DELETE<Any>("/v1/accounts/${usAccount.uid}"))
        assertForbidden(HttpRequest.PATCH("/v1/accounts/${usAccount.uid}", AccountStatusUpdateDto(enabled = false)))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/users"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/users/by-permission"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/roles"))
    }

    @Test
    fun restrictedRootCannotManageUsUsers() {
        assertForbidden(HttpRequest.GET<Any>("/v1/users/${usUser.uid}"))
        assertForbidden(HttpRequest.PUT("/v1/users/${usUser.uid}", UpdateUserDto(firstName = "X", lastName = "Y")))
        assertForbidden(HttpRequest.PATCH("/v1/users/${usUser.uid}", UserStatusUpdateDto(enabled = false)))
        assertForbidden(HttpRequest.DELETE<Any>("/v1/users/${usUser.uid}"))
        assertForbidden(HttpRequest.POST("/v1/users/${usUser.uid}/roles/${usRole.uid}", ""))
        assertForbidden(HttpRequest.GET<Any>("/v1/users/${usUser.uid}/permissions"))
    }

    @Test
    fun restrictedRootCannotManageUsRolesAndGroups() {
        assertForbidden(HttpRequest.POST("/v1/roles", RoleDto(name = "New", accountUid = usAccount.uid)))
        assertForbidden(HttpRequest.GET<Any>("/v1/roles/${usRole.uid}"))
        assertForbidden(HttpRequest.POST("/v1/groups", GroupDto(name = "New", accountUid = usAccount.uid)))
        assertForbidden(HttpRequest.GET<Any>("/v1/groups/${usGroup.uid}"))
        assertForbidden(HttpRequest.GET<Any>("/v1/roles?accountUid=${usAccount.uid}"))
    }

    @Test
    fun restrictedRootCannotMoveUserIntoUsAccount() {
        assertForbidden(
            HttpRequest.PUT(
                "/v1/users/${euUser.uid}",
                UpdateUserDto(firstName = "Eu", lastName = "User", accountUid = usAccount.uid),
            )
        )
        assertEquals(euAccount.id, runBlocking { userRepository.findByUid(euUser.uid)!!.accountId })
    }

    @Test
    fun restrictedUserCannotBeMovedIntoUsAccountByAnyone() {
        assertForbidden(
            HttpRequest.PUT(
                "/v1/users/${restrictedRoot.uid}",
                UpdateUserDto(firstName = "R", lastName = "R", accountUid = usAccount.uid),
            ),
            unrestrictedRoot,
        )
        assertEquals(
            HttpStatus.FORBIDDEN,
            try {
                client.toBlocking().exchange(
                    HttpRequest.PUT("/v1/users/${restrictedRoot.uid}/account", MoveUserToAccountDto(usAccount.uid))
                        .bearerAuth("test-api-token"),
                    String::class.java,
                ).status
            } catch (e: HttpClientResponseException) {
                e.status
            },
        )
        assertEquals(rootAccount.id, runBlocking { userRepository.findByUid(restrictedRoot.uid)!!.accountId })
        assertSuccess(
            HttpRequest.PUT(
                "/v1/users/${restrictedRoot.uid}",
                UpdateUserDto(firstName = "R", lastName = "R", accountUid = euAccount.uid),
            ),
            unrestrictedRoot,
        )
    }

    @Test
    fun restrictedRootCannotCreateUserInUsAccount() {
        assertForbidden(
            HttpRequest.POST(
                "/v1/users/",
                mapOf(
                    "firstName" to "New",
                    "lastName" to "User",
                    "email" to "new.us@example.com",
                    "username" to "new.us@example.com",
                    "accountUid" to usAccount.uid.toString(),
                ),
            )
        )
    }

    @Test
    fun restrictedRootCannotTouchUsLimitsOrApiIntegration() {
        val override = AccountLimitsOverrideRequestDto(limits = mapOf("maxUsersPerAccount" to 5))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/limits/override"))
        assertForbidden(HttpRequest.PUT("/v1/accounts/${usAccount.uid}/limits/override", override))
        assertForbidden(HttpRequest.DELETE<Any>("/v1/accounts/${usAccount.uid}/limits/override"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/limits"))
        assertForbidden(HttpRequest.POST("/v1/accounts/${usAccount.uid}/api-integrations", ""))
    }

    @Test
    fun restrictedRootCannotCreateUsAccount() {
        assertForbidden(
            HttpRequest.POST("/v1/accounts/", AccountDto(accountName = "New Us", appName = AppName.SMILEINSPECTOR, region = "US"))
        )
        assertSuccess(
            HttpRequest.POST("/v1/accounts/", AccountDto(accountName = "New Eu", appName = AppName.SMILEINSPECTOR, region = "EUROPE")),
            restrictedRoot,
        )
    }

    @Test
    fun restrictedRootCannotChangeRegion() {
        assertForbidden(HttpRequest.PUT("/v1/accounts/${euAccount.uid}", accountUpdate(euAccount, euUser, "US")))
        assertEquals(AccountRegion.EUROPE, runBlocking { accountRepository.findByUid(euAccount.uid)!!.region })
        assertSuccess(
            HttpRequest.PUT("/v1/accounts/${euAccount.uid}", accountUpdate(euAccount, euUser, "EUROPE")),
            restrictedRoot,
        )
    }

    @Test
    fun unrestrictedRootHasFullAccess() {
        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}"), unrestrictedRoot)
        assertSuccess(HttpRequest.PUT("/v1/accounts/${usAccount.uid}", accountUpdate(usAccount, usUser)), unrestrictedRoot)
        assertSuccess(HttpRequest.GET<Any>("/v1/users/${usUser.uid}"), unrestrictedRoot)
        assertSuccess(HttpRequest.GET<Any>("/v1/roles/${usRole.uid}"), unrestrictedRoot)
        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/limits/override"), unrestrictedRoot)
    }

    @Test
    fun restrictedRootKeepsAccessToOwnUsAccountOnly() {
        val otherUsAccount = runBlocking { saveAccount("Other Us Customer", AccountRegion.US) }
        val usStaff = runBlocking {
            userGeneratorForSecurityPass.createRootAdmin(
                usAccount, UUID.randomUUID(), "us.staff@example.com", regionRestrictedAccess = true,
            )
        }

        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}"), usStaff)
        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/users"), usStaff)
        assertSuccess(HttpRequest.GET<Any>("/v1/users/${usUser.uid}"), usStaff)
        assertSuccess(HttpRequest.GET<Any>("/v1/roles/${usRole.uid}"), usStaff)
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${otherUsAccount.uid}"), usStaff)
    }

    @Test
    fun accountAdminOfUsAccountUnaffected() {
        val usAdmin = runBlocking {
            userGeneratorForSecurityPass.createUserWithPermission(
                usAccount, UUID.randomUUID(), "us.admin@example.com", Permission.ACCOUNT_ADMIN,
            )
        }

        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}"), usAdmin)
        assertSuccess(HttpRequest.GET<Any>("/v1/users/${usUser.uid}"), usAdmin)
    }

    private fun body(request: MutableHttpRequest<*>, caller: User): String =
        client.toBlocking().retrieve(request.bearerAuth(jwtOf(caller)), String::class.java)

    private fun assertHidesUs(body: String, us: UUID, eu: UUID?) {
        assertFalse(body.contains(us.toString()), "US entity $us leaked: $body")
        eu?.let { assertTrue(body.contains(it.toString()), "EU entity $it missing: $body") }
    }

    private fun assertIncludesUs(body: String, us: UUID) =
        assertTrue(body.contains(us.toString()), "US entity $us missing: $body")

    @Test
    fun restrictedRootSearchAccountsHidesUs() {
        val response = body(HttpRequest.GET<Any>("/v1/accounts/?size=100"), restrictedRoot)

        assertHidesUs(response, usAccount.uid, euAccount.uid)
        val total = Regex("\"totalCount\"\\s*:\\s*(\\d+)").find(response)!!.groupValues[1].toInt()
        val visible = runBlocking { accountRepository.findAll().toList().count { it.region != AccountRegion.US } }
        assertEquals(visible, total)
    }

    @Test
    fun restrictedRootAccountsByUidsHidesUs() {
        val request = mapOf("uids" to listOf(usAccount.uid, euAccount.uid))

        assertHidesUs(body(HttpRequest.POST("/v1/accounts/by-uids", request), restrictedRoot), usAccount.uid, euAccount.uid)
    }

    @Test
    fun restrictedRootUserSearchHidesUsUsers() {
        assertHidesUs(body(HttpRequest.GET<Any>("/v1/users/?size=100"), restrictedRoot), usUser.uid, euUser.uid)
    }

    @Test
    fun restrictedRootUsersAndGroupsByUidsHideUs() {
        val users = mapOf("uids" to listOf(usUser.uid, euUser.uid))
        val groups = mapOf("uids" to listOf(usGroup.uid, euGroup.uid))

        assertHidesUs(body(HttpRequest.POST("/v1/users/by-uids", users), restrictedRoot), usUser.uid, euUser.uid)
        assertHidesUs(body(HttpRequest.POST("/v1/groups/by-uids", groups), restrictedRoot), usGroup.uid, euGroup.uid)
    }

    @Test
    fun restrictedRootRolesAndGroupsListsHideUs() {
        assertHidesUs(body(HttpRequest.GET<Any>("/v1/roles?size=100"), restrictedRoot), usRole.uid, euRole.uid)
        assertHidesUs(body(HttpRequest.GET<Any>("/v1/groups"), restrictedRoot), usGroup.uid, euGroup.uid)
    }

    @Test
    fun restrictedRootListsKeepOwnUsAccountOnly() {
        val otherUsAccount = runBlocking { saveAccount("Other Us Customer", AccountRegion.US) }
        val usStaff = runBlocking {
            userGeneratorForSecurityPass.createRootAdmin(
                usAccount, UUID.randomUUID(), "us.staff@example.com", regionRestrictedAccess = true,
            )
        }
        val accounts = mapOf("uids" to listOf(usAccount.uid, otherUsAccount.uid))

        assertHidesUs(body(HttpRequest.GET<Any>("/v1/accounts/?size=100"), usStaff), otherUsAccount.uid, usAccount.uid)
        assertHidesUs(body(HttpRequest.POST("/v1/accounts/by-uids", accounts), usStaff), otherUsAccount.uid, usAccount.uid)
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/users/?size=100"), usStaff), usUser.uid)
        assertIncludesUs(body(HttpRequest.POST("/v1/users/by-uids", mapOf("uids" to listOf(usUser.uid))), usStaff), usUser.uid)
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/roles?size=100"), usStaff), usRole.uid)
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/groups"), usStaff), usGroup.uid)
        assertIncludesUs(body(HttpRequest.POST("/v1/groups/by-uids", mapOf("uids" to listOf(usGroup.uid))), usStaff), usGroup.uid)
    }

    @Test
    fun unrestrictedRootListsIncludeUs() {
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/accounts/?size=100"), unrestrictedRoot), usAccount.uid)
        assertIncludesUs(
            body(HttpRequest.POST("/v1/accounts/by-uids", mapOf("uids" to listOf(usAccount.uid))), unrestrictedRoot),
            usAccount.uid,
        )
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/users/?size=100"), unrestrictedRoot), usUser.uid)
        assertIncludesUs(
            body(HttpRequest.POST("/v1/users/by-uids", mapOf("uids" to listOf(usUser.uid))), unrestrictedRoot),
            usUser.uid,
        )
        assertIncludesUs(
            body(HttpRequest.POST("/v1/groups/by-uids", mapOf("uids" to listOf(usGroup.uid))), unrestrictedRoot),
            usGroup.uid,
        )
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/roles?size=100"), unrestrictedRoot), usRole.uid)
        assertIncludesUs(body(HttpRequest.GET<Any>("/v1/groups"), unrestrictedRoot), usGroup.uid)
    }

    @Test
    fun cmsReaderByUidsUnaffected() {
        val users = mapOf("uids" to listOf(usUser.uid))

        assertIncludesUs(body(HttpRequest.POST("/v1/users/by-uids", users), euUser), usUser.uid)
    }

    @Test
    fun flaggedNonRootUserIsNotRestricted() {
        val flaggedReader = runBlocking {
            userGeneratorForSecurityPass.createUserWithPermission(
                euAccount, UUID.randomUUID(), "flagged.reader@example.com", Permission.CASES_READ,
                regionRestrictedAccess = true,
            )
        }
        val flaggedUsAdmin = runBlocking {
            userGeneratorForSecurityPass.createUserWithPermission(
                usAccount, UUID.randomUUID(), "flagged.us.admin@example.com", Permission.ACCOUNT_ADMIN,
                regionRestrictedAccess = true,
            )
        }

        assertIncludesUs(
            body(HttpRequest.POST("/v1/users/by-uids", mapOf("uids" to listOf(usUser.uid))), flaggedReader),
            usUser.uid,
        )
        assertSuccess(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/roles"), flaggedUsAdmin)
    }

    @Test
    fun restrictedRootWithSubAccountPermissionCannotReadUsSubAccount() {
        runBlocking {
            val extra = userGeneratorForSecurityPass.createUserWithPermission(
                rootAccount, UUID.randomUUID(), "tmp.sub.manager@example.com", Permission.MANAGE_SUB_ACCOUNTS,
            )
            val subManagerRoleId = userRoleRepository.findAll().toList().first { it.userId == extra.id }.roleId
            userRoleRepository.save(UserRole(userId = restrictedRoot.id, roleId = subManagerRoleId))
            accountHierarchyRepository.save(
                AccountHierarchy(parentAccountId = rootAccount.id, childAccountId = usAccount.id, createdBy = restrictedRoot.id)
            )
        }

        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/roles"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/users"))
        assertForbidden(HttpRequest.GET<Any>("/v1/accounts/${usAccount.uid}/limits"))
        assertForbidden(HttpRequest.GET<Any>("/v1/users/by-email/account?email=${usUser.email}"))
    }

    @Test
    fun restrictedRootCannotStartFullImport() {
        assertForbidden(HttpRequest.POST("/v1/users/actions/import", ""))
    }
}
