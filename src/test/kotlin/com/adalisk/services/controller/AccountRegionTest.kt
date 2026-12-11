package com.adalisk.services.controller

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountRegion
import com.adalisk.services.dto.AccountUidsRequestDto
import com.adalisk.services.dto.AccountWithOwnerDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.ListResponse
import com.adalisk.services.dto.PaginatedResponse
import com.adalisk.services.dto.RegionRestrictedAccountsDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.entity.Account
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
class AccountRegionTest {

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

    private fun createAccount(dto: AccountDto, jwt: String = rootJwt): AccountDto =
        client.toBlocking().retrieve(HttpRequest.POST("/v1/accounts/", dto).bearerAuth(jwt), AccountDto::class.java)

    private fun getAccount(uid: UUID): AccountDto =
        client.toBlocking().retrieve(HttpRequest.GET<Any>("/v1/accounts/$uid").bearerAuth(rootJwt), AccountDto::class.java)

    private fun setRegion(uid: UUID, region: AccountRegion) = runBlocking {
        val account = accountRepository.findByUid(uid)!!
        accountRepository.update(account.copy(region = region))
    }

    private fun createSubAccountManager(email: String): UserDto {
        val owner = client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=${AppName.SMILEINSPECTOR}",
                UserDto(firstName = "Owner", lastName = email, email = email, accountUid = null, username = email),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )
        runBlocking {
            val template = roleTemplateRepository.findByRoleName(RoleName.SUB_ACCOUNT_MANAGER)!!
            val account = accountRepository.findByUid(owner.accountUid!!)!!
            val role = roleService.createFromTemplateUidForAccount(template.uid, account.id)
            val roleId = roleRepository.findByUid(role.uid!!)!!.id
            val userId = userRepository.findByUid(owner.uid!!)!!.id
            userRoleRepository.save(UserRole(userId = userId, roleId = roleId))
        }
        return owner
    }

    @Test
    fun createAccountDefaultsRegionToOther() {
        val created = createAccount(AccountDto(accountName = "Default", appName = AppName.SMILEINSPECTOR))

        assertEquals("OTHER", created.region)
        assertEquals("OTHER", getAccount(created.uid!!).region)
    }

    @Test
    fun createAccountWithRegionUs() {
        val created = createAccount(AccountDto(accountName = "Us", appName = AppName.SMILEINSPECTOR, region = "US"))

        assertEquals("US", created.region)
        assertEquals("US", getAccount(created.uid!!).region)
    }

    @Test
    fun createAccountWithUnknownRegionIs400() {
        val e = assertThrows<HttpClientResponseException> {
            createAccount(AccountDto(accountName = "Asia", appName = AppName.SMILEINSPECTOR, region = "ASIA"))
        }

        assertEquals(HttpStatus.BAD_REQUEST, e.status)
    }

    @Test
    fun subAccountInheritsParentRegion() {
        val parentOwner = createSubAccountManager("parent@example.com")
        setRegion(parentOwner.accountUid!!, AccountRegion.EUROPE)
        val parentJwt = userGeneratorForSecurityPass.generateTestJwt(sub = parentOwner.uid.toString())

        val sub = createAccount(
            AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR, region = "US"),
            parentJwt,
        )

        assertEquals("EUROPE", getAccount(sub.uid!!).region)
    }

    @Test
    fun updateAccountWithoutRegionKeepsRegion() {
        val created = createAccount(AccountDto(accountName = "Eu", appName = AppName.SMILEINSPECTOR, region = "EUROPE"))

        client.toBlocking().exchange(
            HttpRequest.PUT(
                "/v1/accounts/${created.uid}",
                AccountDto(accountName = "Eu renamed", appName = AppName.SMILEINSPECTOR, ownerUid = created.ownerUid),
            ).bearerAuth(rootJwt),
            AccountDto::class.java,
        )

        assertEquals("EUROPE", getAccount(created.uid!!).region)
    }

    @Test
    fun updateAccountChangesRegion() {
        val created = createAccount(AccountDto(accountName = "Eu", appName = AppName.SMILEINSPECTOR, region = "EUROPE"))

        client.toBlocking().exchange(
            HttpRequest.PUT(
                "/v1/accounts/${created.uid}",
                AccountDto(accountName = "Eu", appName = AppName.SMILEINSPECTOR, ownerUid = created.ownerUid, region = "US"),
            ).bearerAuth(rootJwt),
            AccountDto::class.java,
        )

        assertEquals("US", getAccount(created.uid!!).region)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun searchAndByUidsReturnRegion() {
        val created = createAccount(AccountDto(accountName = "UsSearch", appName = AppName.SMILEINSPECTOR, region = "US"))

        val searched = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/?searchTerm=UsSearch").bearerAuth(rootJwt),
            accountListArgument,
        ).items as List<AccountWithOwnerDto>
        val byUids = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/by-uids", AccountUidsRequestDto(listOf(created.uid!!))).bearerAuth(rootJwt),
            Argument.of(ListResponse::class.java, AccountWithOwnerDto::class.java),
        ).items as List<AccountWithOwnerDto>

        assertEquals(listOf("US"), searched.map { it.region })
        assertEquals(listOf("US"), byUids.map { it.region })
    }

    @Test
    fun effectivePermissionsCarryRegionAndFlag() {
        setRegion(rootAccount.uid, AccountRegion.EUROPE)

        val permissions = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/current/permissions").bearerAuth(rootJwt),
            UserEffectivePermissionsDto::class.java,
        )

        assertEquals("EUROPE", permissions.accountRegion)
        assertFalse(permissions.regionRestrictedAccess)
    }

    @Test
    fun regionRestrictedReturnsUsAccounts() {
        val us = createAccount(AccountDto(accountName = "Us", appName = AppName.SMILEINSPECTOR, region = "US"))
        val eu = createAccount(AccountDto(accountName = "Eu", appName = AppName.SMILEINSPECTOR, region = "EUROPE"))

        val result = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/region-restricted").bearerAuth(rootJwt),
            RegionRestrictedAccountsDto::class.java,
        )

        assertTrue(us.uid in result.accountUids)
        assertFalse(eu.uid in result.accountUids)
    }

    @Test
    fun regionRestrictedIsRootOnly() {
        val admin = runBlocking {
            userGeneratorForSecurityPass.createUserWithPermission(
                rootAccount, UUID.randomUUID(), "admin@example.com", Permission.ACCOUNT_ADMIN,
            )
        }

        val e = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<Any>("/v1/accounts/region-restricted")
                    .bearerAuth(userGeneratorForSecurityPass.generateTestJwt(sub = admin.uid.toString())),
                RegionRestrictedAccountsDto::class.java,
            )
        }

        assertTrue(e.status == HttpStatus.FORBIDDEN || e.status == HttpStatus.UNAUTHORIZED)
    }
}
