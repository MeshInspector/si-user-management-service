package com.adalisk.services.controller

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RoleExtendedDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.dto.UserExistsRequestDto
import com.adalisk.services.dto.UserExistsResponseDto
import com.adalisk.services.dto.UsersListItemDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountHierarchy
import com.adalisk.services.entity.User
import com.adalisk.services.entity.UserRole
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.RoleTemplateRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.service.RoleService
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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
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
class AccountHierarchyTest {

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
    lateinit var groupRoleRepository: GroupRoleRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var roleTemplateRepository: RoleTemplateRepository

    @Inject
    lateinit var roleService: RoleService

    @Inject
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    private val rootJwt get() = userGeneratorForSecurityPass.generateTestJwt()

    private lateinit var rootAccount: Account

    private val accountListArgument = Argument.of(PaginatedResponse::class.java, AccountWithOwnerDto::class.java)

    @BeforeEach
    fun clearDatabase() = runBlocking {
        accountHierarchyRepository.deleteAll()
        userRoleRepository.deleteAll()
        groupRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        roleRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        rootAccount = accountRepository.save(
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

    private fun createAccountOwner(email: String, appName: AppName = AppName.SMILEINSPECTOR): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=$appName",
                UserDto(firstName = "Owner", lastName = email, email = email, accountUid = null, username = email),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

    private fun grantSubAccountManagerRole(user: UserDto) = runBlocking {
        val template = roleTemplateRepository.findByRoleName(RoleName.SUB_ACCOUNT_MANAGER)!!
        val account = accountRepository.findByUid(user.accountUid!!)!!
        val role = roleService.createFromTemplateUidForAccount(template.uid, account.id)
        val roleId = roleRepository.findByUid(role.uid!!)!!.id
        val userId = userRepository.findByUid(user.uid!!)!!.id
        userRoleRepository.save(UserRole(userId = userId, roleId = roleId))
    }

    private fun createParentOwner(email: String, appName: AppName = AppName.SMILEINSPECTOR): UserDto {
        val owner = createAccountOwner(email, appName)
        grantSubAccountManagerRole(owner)
        return owner
    }

    private fun jwtOf(user: UserDto) = userGeneratorForSecurityPass.generateTestJwt(sub = user.uid.toString())

    private fun createAccount(dto: AccountDto, jwt: String): AccountDto =
        client.toBlocking().retrieve(HttpRequest.POST("/v1/accounts/", dto).bearerAuth(jwt), AccountDto::class.java)

    @Suppress("UNCHECKED_CAST")
    private fun currentSubAccounts(jwt: String, query: String = ""): List<AccountWithOwnerDto> =
        currentSubAccountsPage(jwt, query).items as List<AccountWithOwnerDto>

    private fun currentSubAccountsPage(jwt: String, query: String = ""): PaginatedResponse<*> =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/current/sub-accounts$query").bearerAuth(jwt),
            accountListArgument,
        )

    @Suppress("UNCHECKED_CAST")
    private fun searchAccounts(jwt: String, query: String = ""): List<AccountWithOwnerDto> =
        (client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/$query").bearerAuth(jwt),
            accountListArgument,
        ).items as List<AccountWithOwnerDto>)

    @Test
    fun subAccountManagerTemplateContainsOnlyManageSubAccounts() = runBlocking {
        val template = roleTemplateRepository.findByRoleName(RoleName.SUB_ACCOUNT_MANAGER)!!

        assertFalse(template.defaultRole)
        assertEquals(
            listOf(Permission.MANAGE_SUB_ACCOUNTS),
            roleTemplateRepository.findPermissionsByRoleTemplateId(template.id).map { it.code },
        )
    }

    @Test
    fun rootAdminCreatesAccountWithoutHierarchyLink() {
        val created = createAccount(AccountDto(accountName = "Standalone", appName = AppName.SMILEINSPECTOR), rootJwt)

        assertNull(created.parentAccountUid)
        assertEquals(0, runBlocking { accountHierarchyRepository.count() })
    }

    @Test
    fun parentCreatesSubAccountInheritingAppNameOwnedByCaller() {
        val parentOwner = createParentOwner("parent@example.com", AppName.MESHINSPECTOR)

        val sub = createAccount(
            AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR, systemAccount = true),
            jwtOf(parentOwner),
        )

        assertEquals(parentOwner.accountUid, sub.parentAccountUid)
        assertEquals(AppName.MESHINSPECTOR, sub.appName)
        assertEquals(parentOwner.uid, sub.ownerUid)
        assertFalse(runBlocking { accountRepository.findByUid(sub.uid!!)!!.systemAccount })

        val fetched = client.toBlocking().retrieve(
            HttpRequest.GET<AccountDto>("/v1/accounts/${sub.uid}").bearerAuth(rootJwt),
            AccountDto::class.java,
        )
        assertEquals(parentOwner.accountUid, fetched.parentAccountUid)
        assertNotNull(fetched.parentAccountName)
        assertEquals(parentOwner.uid, fetched.ownerUid)
    }

    @Test
    fun parentCanSetItselfAsOwnerExplicitly() {
        val parentOwner = createParentOwner("parent@example.com")

        val sub = createAccount(
            AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR, ownerUid = parentOwner.uid),
            jwtOf(parentOwner),
        )

        assertEquals(parentOwner.uid, sub.ownerUid)
    }

    @Test
    fun parentCannotAssignAnotherUserAsOwnerOfSubAccount() {
        val parentOwner = createParentOwner("parent@example.com")
        val otherUser = createAccountOwner("other@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            createAccount(
                AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR, ownerUid = otherUser.uid),
                jwtOf(parentOwner),
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
        assertEquals(0, runBlocking { accountHierarchyRepository.count() })
    }

    @Test
    fun userWithoutManageSubAccountsCannotCreateOrSearchAccounts() {
        val owner = createAccountOwner("plain@example.com")

        val createException = assertThrows<HttpClientResponseException> {
            createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(owner))
        }
        val searchException = assertThrows<HttpClientResponseException> { searchAccounts(jwtOf(owner)) }

        assertEquals(HttpStatus.UNAUTHORIZED, createException.status)
        assertEquals(HttpStatus.UNAUTHORIZED, searchException.status)
    }

    @Test
    fun subAccountManagerCannotSearchAllAccounts() {
        val parent = createParentOwner("parent@example.com")
        createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val exception = assertThrows<HttpClientResponseException> { searchAccounts(jwtOf(parent)) }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    private val roleListArgument = Argument.of(PaginatedResponse::class.java, RoleExtendedDto::class.java)

    private val userListArgument = Argument.of(PaginatedResponse::class.java, UsersListItemDto::class.java)

    @Test
    fun parentReadsItsSubAccountAndItsRoles() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val fetched = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${sub.uid}").bearerAuth(jwtOf(parent)),
            AccountDto::class.java,
        )
        val roles = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${sub.uid}/roles?size=100").bearerAuth(jwtOf(parent)),
            roleListArgument,
        ).items.map { (it as RoleExtendedDto).name }

        assertEquals(parent.accountUid, fetched.parentAccountUid)
        assertTrue(roles.containsAll(listOf(RoleName.ACCOUNT_ADMIN, RoleName.ACCOUNT_OWNER, RoleName.TECHNICIAN)))
    }

    @Test
    fun parentReadsUsersOfItsSubAccount() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/",
                UserDto(firstName = "Sub", lastName = "User", email = "sub@example.com", accountUid = sub.uid, username = "sub"),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

        val users = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${sub.uid}/users").bearerAuth(jwtOf(parent)),
            userListArgument,
        ).items.map { (it as UsersListItemDto).email }

        assertEquals(listOf("sub@example.com"), users)
    }

    @Test
    fun parentCannotReadUsersOfForeignSubAccount() {
        val parentA = createParentOwner("parent.a@example.com")
        val parentB = createParentOwner("parent.b@example.com")
        val subB = createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parentB))

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<Any>("/v1/accounts/${subB.uid}/users").bearerAuth(jwtOf(parentA)),
                userListArgument,
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun parentCannotReadForeignSubAccount() {
        val parentA = createParentOwner("parent.a@example.com")
        val parentB = createParentOwner("parent.b@example.com")
        val subB = createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parentB))

        val accountException = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<Any>("/v1/accounts/${subB.uid}").bearerAuth(jwtOf(parentA)),
                AccountDto::class.java,
            )
        }
        val rolesException = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<Any>("/v1/accounts/${subB.uid}/roles").bearerAuth(jwtOf(parentA)),
                roleListArgument,
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, accountException.status)
        assertEquals(HttpStatus.FORBIDDEN, rolesException.status)
    }

    @Test
    fun rootAdminFiltersByRelation() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val all = searchAccounts(rootJwt)
        val parents = searchAccounts(rootJwt, "?relation=PARENT")
        val subAccounts = searchAccounts(rootJwt, "?relation=SUB")

        assertTrue(all.size > 2)
        assertEquals(listOf(parent.accountUid.toString()), parents.map { it.uid })
        assertEquals(listOf(sub.uid.toString()), subAccounts.map { it.uid })
        assertEquals(parent.accountUid, subAccounts.single().parentAccountUid)
    }

    @Test
    fun rootAdminListsSubAccountsOfOneAccount() {
        val parentA = createParentOwner("parent-a@example.com")
        val parentB = createParentOwner("parent-b@example.com")
        val subA = createAccount(AccountDto(accountName = "Sub A", appName = AppName.SMILEINSPECTOR), jwtOf(parentA))
        createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parentB))

        @Suppress("UNCHECKED_CAST")
        val items = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${parentA.accountUid}/sub-accounts").bearerAuth(rootJwt),
            accountListArgument,
        ).items as List<AccountWithOwnerDto>

        assertEquals(listOf(subA.uid.toString()), items.map { it.uid })
    }

    @Test
    fun onlyRootAdminListsSubAccountsOfAnAccount() {
        val parent = createParentOwner("parent@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<Any>("/v1/accounts/${parent.accountUid}/sub-accounts").bearerAuth(jwtOf(parent)),
                accountListArgument,
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun parentListsOnlyItsOwnSubAccountsViaCurrentAccount() {
        val parentA = createParentOwner("parent-a@example.com")
        val parentB = createParentOwner("parent-b@example.com")
        val subA = createAccount(AccountDto(accountName = "Sub A", appName = AppName.SMILEINSPECTOR), jwtOf(parentA))
        createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parentB))

        val items = currentSubAccounts(jwtOf(parentA))

        assertEquals(listOf(subA.uid.toString()), items.map { it.uid })
        assertEquals(parentA.accountUid, items.single().parentAccountUid)
    }

    @Test
    fun currentSubAccountsAreFilteredBySearchTerm() {
        val parent = createParentOwner("parent@example.com")
        val alpha = createAccount(AccountDto(accountName = "Alpha Clinic", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        createAccount(AccountDto(accountName = "Beta Lab", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val items = currentSubAccounts(jwtOf(parent), "?searchTerm=alpha")

        assertEquals(listOf(alpha.uid.toString()), items.map { it.uid })
    }

    @Test
    fun currentSubAccountsDefaultToFirstHundredAndAcceptExplicitPaging() {
        val parent = createParentOwner("parent@example.com")
        createAccount(AccountDto(accountName = "Sub A", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val defaultPage = currentSubAccountsPage(jwtOf(parent))
        val explicitPage = currentSubAccountsPage(jwtOf(parent), "?page=1&size=1")

        assertEquals(2, defaultPage.items.size)
        assertEquals(100, defaultPage.pageSize)
        assertEquals(2L, explicitPage.totalCount)
        assertEquals(1, explicitPage.items.size)
        assertEquals(1, explicitPage.page)
    }

    @Test
    fun rootAdminWithManageSubAccountsListsOnlyItsOwnSubAccounts() {
        val otherParent = createParentOwner("parent@example.com")
        createAccount(AccountDto(accountName = "Foreign Sub", appName = AppName.SMILEINSPECTOR), jwtOf(otherParent))
        val rootUser = UserDto(
            uid = UUID.fromString("00000000-0000-0000-0000-0000000000ad"),
            firstName = "Test",
            lastName = "User",
            email = "test.user@example.com",
            accountUid = rootAccount.uid,
            username = "testuser",
        )
        grantSubAccountManagerRole(rootUser)
        val ownSub = createAccount(AccountDto(accountName = "Own Sub", appName = AppName.SMILEINSPECTOR), rootJwt)
        runBlocking {
            accountHierarchyRepository.save(
                AccountHierarchy(
                    parentAccountId = rootAccount.id,
                    childAccountId = accountRepository.findByUid(ownSub.uid!!)!!.id,
                    createdBy = userRepository.findByUid(rootUser.uid!!)!!.id,
                )
            )
        }

        val items = currentSubAccounts(rootJwt)

        assertEquals(listOf(ownSub.uid.toString()), items.map { it.uid })
    }

    @Test
    fun userWithoutManageSubAccountsCannotListCurrentSubAccounts() {
        val owner = createAccountOwner("owner@example.com")

        val exception = assertThrows<HttpClientResponseException> { currentSubAccounts(jwtOf(owner)) }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun effectivePermissionsContainParentAccount() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/",
                UserDto(firstName = "Sub", lastName = "User", email = "sub@example.com", accountUid = sub.uid, username = "sub"),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

        val subPermissions = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/current/permissions").bearerAuth(jwtOf(subUser)),
            UserEffectivePermissionsDto::class.java,
        )
        val parentPermissions = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/current/permissions").bearerAuth(jwtOf(parent)),
            UserEffectivePermissionsDto::class.java,
        )

        assertEquals(parent.accountUid, subPermissions.parentAccountUid)
        assertNotNull(subPermissions.parentAccountName)
        assertNull(parentPermissions.parentAccountUid)
        assertTrue(parentPermissions.permissions.any { it.permissionCode == Permission.MANAGE_SUB_ACCOUNTS })
    }

    @Test
    fun parentAccountWithSubAccountsCannotBeDeleted() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(HttpRequest.DELETE<Any>("/v1/accounts/${parent.accountUid}").bearerAuth(rootJwt), Any::class.java)
        }
        assertEquals(HttpStatus.BAD_REQUEST, exception.status)

        client.toBlocking().exchange(HttpRequest.DELETE<Any>("/v1/accounts/${sub.uid}").bearerAuth(rootJwt), Any::class.java)
        assertEquals(0, runBlocking { accountHierarchyRepository.count() })
    }

    private fun createUserIn(accountUid: UUID, email: String): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/",
                UserDto(firstName = "User", lastName = email, email = email, accountUid = accountUid, username = email),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

    private fun deleteUser(user: UserDto, jwt: String = rootJwt) =
        client.toBlocking().exchange(HttpRequest.DELETE<Any>("/v1/users/${user.uid}").bearerAuth(jwt), Any::class.java)

    private fun grantAccountAdminRole(user: UserDto) = runBlocking {
        val account = accountRepository.findByUid(user.accountUid!!)!!
        val role = roleRepository.findRoleByName(account.id, RoleName.ACCOUNT_ADMIN)!!
        val userId = userRepository.findByUid(user.uid!!)!!.id
        userRoleRepository.save(UserRole(userId = userId, roleId = role.id))
    }

    private fun getUser(uid: UUID?, jwt: String): UserDto =
        client.toBlocking().retrieve(HttpRequest.GET<Any>("/v1/users/$uid").bearerAuth(jwt), UserDto::class.java)

    @Test
    fun subAccountAdminReadsOwnerFromParentAccount() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subAdmin = createUserIn(sub.uid!!, "sub@example.com")
        grantAccountAdminRole(subAdmin)

        val owner = getUser(sub.ownerUid, jwtOf(subAdmin))

        assertEquals(parent.uid, owner.uid)
        assertEquals(parent.accountUid, owner.accountUid)
    }

    @Test
    fun subAccountAdminCannotReadOtherUsersOfParentAccount() {
        val parent = createParentOwner("parent@example.com")
        val parentColleague = createUserIn(parent.accountUid!!, "colleague@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subAdmin = createUserIn(sub.uid!!, "sub@example.com")
        grantAccountAdminRole(subAdmin)

        val exception = assertThrows<HttpClientResponseException> { getUser(parentColleague.uid, jwtOf(subAdmin)) }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun deletingLastUserOfAccountOwnedBySomeoneElseDeletesTheAccount() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")

        deleteUser(subUser)

        assertNull(runBlocking { accountRepository.findByUid(sub.uid!!) })
        assertNotNull(runBlocking { accountRepository.findByUid(parent.accountUid!!) })
    }

    @Test
    fun deletingOwnerKeepsOtherOwnedAccountsWithoutOwner() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")

        deleteUser(parent)

        val parentAccount = runBlocking { accountRepository.findByUid(parent.accountUid!!) }
        val subAccount = runBlocking { accountRepository.findByUid(sub.uid!!) }
        assertNotNull(parentAccount, "A parent account with sub-accounts is kept even without users")
        assertNotNull(subAccount)
        assertNull(subAccount!!.accountOwnerId)
        assertNotNull(runBlocking { userRepository.findByUid(subUser.uid!!) })
    }

    private fun getAccountByUserEmail(email: String, jwt: String): AccountDto =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/by-email/account?email=$email").bearerAuth(jwt),
            AccountDto::class.java,
        )

    @Test
    fun parentResolvesAccountOfSubAccountUserByEmail() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        createUserIn(sub.uid!!, "sub@example.com")

        val account = getAccountByUserEmail("SUB@example.com", jwtOf(parent))

        assertEquals(sub.uid, account.uid)
        assertEquals(parent.accountUid, account.parentAccountUid)
    }

    @Test
    fun userResolvesOwnAccountByColleagueEmail() {
        val owner = createAccountOwner("owner@example.com")
        val colleague = createUserIn(owner.accountUid!!, "colleague@example.com")

        val account = getAccountByUserEmail("owner@example.com", jwtOf(colleague))

        assertEquals(owner.accountUid, account.uid)
    }

    @Test
    fun subAccountUserCannotResolveParentAccountByEmail() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val parentColleague = createUserIn(parent.accountUid!!, "colleague@example.com")
        val subUser = createUserIn(sub.uid!!, "sub@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            getAccountByUserEmail(parentColleague.email, jwtOf(subUser))
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun cannotResolveAccountOfForeignUserByEmail() {
        val parent = createParentOwner("parent@example.com")
        val foreign = createAccountOwner("foreign@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            getAccountByUserEmail(foreign.email, jwtOf(parent))
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun resolvingAccountByUnknownEmailReturnsNotFound() {
        val owner = createAccountOwner("owner@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            getAccountByUserEmail("missing@example.com", jwtOf(owner))
        }

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
    }

    private fun existsByEmail(email: String, jwt: String): UserExistsResponseDto =
        client.toBlocking().retrieve(
            HttpRequest.POST("/v1/users/exists-by-email", UserExistsRequestDto(email = email)).bearerAuth(jwt),
            UserExistsResponseDto::class.java,
        )

    @Test
    fun subAccountManagerChecksWhetherEmailIsTaken() {
        val owner = createAccountOwner("owner@example.com")
        val manager = createUserIn(owner.accountUid!!, "manager@example.com")
        grantSubAccountManagerRole(manager)
        createAccountOwner("foreign@example.com")

        assertTrue(existsByEmail("FOREIGN@example.com", jwtOf(manager)).exists)
        assertFalse(existsByEmail("missing@example.com", jwtOf(manager)).exists)
    }

    @Test
    fun userWithoutManageSubAccountsCannotCheckWhetherEmailIsTaken() {
        val owner = createAccountOwner("owner@example.com")
        val user = createUserIn(owner.accountUid!!, "user@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            existsByEmail("owner@example.com", jwtOf(user))
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.status)
    }

    @Test
    fun subAccountManagerDeletesUserInOwnSubAccount() {
        val owner = createAccountOwner("owner@example.com")
        val manager = createUserIn(owner.accountUid!!, "manager@example.com")
        grantSubAccountManagerRole(manager)
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(manager))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")

        val response = deleteUser(subUser, jwtOf(manager))

        assertEquals(HttpStatus.NO_CONTENT, response.status)
        assertNull(runBlocking { userRepository.findByUid(subUser.uid!!) })
    }

    @Test
    fun subAccountManagerCannotDeleteUserInForeignSubAccount() {
        val parentA = createParentOwner("parent.a@example.com")
        val parentB = createParentOwner("parent.b@example.com")
        val subB = createAccount(AccountDto(accountName = "Sub B", appName = AppName.SMILEINSPECTOR), jwtOf(parentB))
        val subBUser = createUserIn(subB.uid!!, "sub.b@example.com")

        val exception = assertThrows<HttpClientResponseException> {
            deleteUser(subBUser, jwtOf(parentA))
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun subAccountManagerWithoutAccountAdminCannotDeleteParentAccountUsers() {
        val owner = createAccountOwner("owner@example.com")
        val manager = createUserIn(owner.accountUid!!, "manager@example.com")
        grantSubAccountManagerRole(manager)
        val colleague = createUserIn(owner.accountUid!!, "colleague@example.com")

        val colleagueException = assertThrows<HttpClientResponseException> {
            deleteUser(colleague, jwtOf(manager))
        }
        assertEquals(HttpStatus.FORBIDDEN, colleagueException.status)

        val selfException = assertThrows<HttpClientResponseException> {
            deleteUser(manager, jwtOf(manager))
        }
        assertEquals(HttpStatus.FORBIDDEN, selfException.status)
    }

    @Test
    fun subAccountUserWithManageSubAccountsCannotDeleteParentAccountUser() {
        val parent = createParentOwner("parent@example.com")
        val parentColleague = createUserIn(parent.accountUid!!, "colleague@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")
        grantSubAccountManagerRole(subUser)

        val exception = assertThrows<HttpClientResponseException> {
            deleteUser(parentColleague, jwtOf(subUser))
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.status)
    }

    @Test
    fun subAccountManagerDeletingLastUserKeepsTheSubAccount() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")

        val response = deleteUser(subUser, jwtOf(parent))

        assertEquals(HttpStatus.NO_CONTENT, response.status)
        assertNull(runBlocking { userRepository.findByUid(subUser.uid!!) })
        assertNotNull(runBlocking { accountRepository.findByUid(sub.uid!!) })
        assertTrue(runBlocking { accountHierarchyRepository.existsByParentAccountUidAndChildAccountUid(parent.accountUid!!, sub.uid!!) })
    }

    @Test
    fun subAccountManagerDeletingLastUserWhoOwnsTheSubAccountClearsTheOwner() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subUser = createUserIn(sub.uid!!, "sub@example.com")
        runBlocking {
            val subAccount = accountRepository.findByUid(sub.uid!!)!!
            val subUserId = userRepository.findByUid(subUser.uid!!)!!.id
            accountRepository.update(subAccount.copy(accountOwnerId = subUserId))
        }

        val response = deleteUser(subUser, jwtOf(parent))

        assertEquals(HttpStatus.NO_CONTENT, response.status)
        val remainingSub = runBlocking { accountRepository.findByUid(sub.uid!!) }
        assertNotNull(remainingSub)
        assertNull(remainingSub!!.accountOwnerId)
    }

    @Test
    fun subAccountManagerCannotDeleteOwnerWhenOtherUsersExist() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val ownerUser = createUserIn(sub.uid!!, "owner@example.com")
        createUserIn(sub.uid!!, "other@example.com")
        runBlocking {
            val subAccount = accountRepository.findByUid(sub.uid!!)!!
            val ownerUserId = userRepository.findByUid(ownerUser.uid!!)!!.id
            accountRepository.update(subAccount.copy(accountOwnerId = ownerUserId))
        }

        val exception = assertThrows<HttpClientResponseException> {
            deleteUser(ownerUser, jwtOf(parent))
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }

    @Test
    fun subAccountManagerCannotDeleteServiceUser() {
        val parent = createParentOwner("parent@example.com")
        val sub = createAccount(AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR), jwtOf(parent))
        val subAccountId = runBlocking { accountRepository.findByUid(sub.uid!!)!!.id }
        val serviceUser = runBlocking {
            userRepository.save(
                User(
                    uid = UUID.randomUUID(),
                    firstName = "Service",
                    lastName = "User",
                    email = "service@example.com",
                    accountId = subAccountId,
                    username = "service",
                    serviceUser = true,
                )
            )
        }

        val exception = assertThrows<HttpClientResponseException> {
            client.toBlocking().exchange(
                HttpRequest.DELETE<Any>("/v1/users/${serviceUser.uid}").bearerAuth(jwtOf(parent)),
                Any::class.java,
            )
        }

        assertEquals(HttpStatus.BAD_REQUEST, exception.status)
    }
}
