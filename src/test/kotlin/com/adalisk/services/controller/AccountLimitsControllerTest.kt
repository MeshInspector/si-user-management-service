package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.constant.RoleName
import com.adalisk.services.dto.AccountDto
import com.adalisk.services.dto.AccountLimitsDto
import com.adalisk.services.dto.AccountLimitsOverrideRequestDto
import com.adalisk.services.dto.AccountLimitsOverrideResponseDto
import com.adalisk.services.dto.AccountUsersLimitDto
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.UserRole
import com.adalisk.services.limits.AccountLimit
import com.adalisk.services.limits.InMemoryAccountLimitsStorage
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
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class AccountLimitsControllerTest {

    companion object {
        private const val API_TOKEN = "test-api-token"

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

    @Inject
    lateinit var limitsStorage: InMemoryAccountLimitsStorage

    private val rootJwt get() = userGeneratorForSecurityPass.generateTestJwt()

    @BeforeEach
    fun setUp() = runBlocking {
        accountHierarchyRepository.deleteAll()
        userRoleRepository.deleteAll()
        groupRoleRepository.deleteAll()
        rolePermissionRepository.deleteAll()
        roleRepository.deleteAll()
        userRepository.deleteAllExceptDefaultUsers()
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        val rootAccount = accountRepository.save(
            Account(
                uid = UUID.randomUUID(),
                accountName = "Root Admin Account",
                accountOwnerId = DEFAULT_ACCOUNT_OWNER_ID,
                appName = AppName.SMILEINSPECTOR,
            )
        )
        userGeneratorForSecurityPass.createUserWithAdminPermissions(rootAccount)

        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 20, AccountLimit.MAX_ROLES_PER_ACCOUNT to 10))
        limitsStorage.setPlan("enterprise", mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 50))
    }

    @AfterEach
    fun tearDown() = limitsStorage.clear()

    private fun createAccountOwner(email: String): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.POST(
                "/v1/users/?appName=${AppName.SMILEINSPECTOR}",
                UserDto(firstName = "Owner", lastName = email, email = email, accountUid = null, username = email),
            ).bearerAuth(rootJwt),
            UserDto::class.java,
        )

    private fun jwtOf(user: UserDto) = userGeneratorForSecurityPass.generateTestJwt(sub = user.uid.toString())

    private fun setPlanCode(accountUid: UUID, planCode: String) = runBlocking {
        val state = accountBillingStateRepository.findByAccountUid(accountUid)!!
        accountBillingStateRepository.update(state.copy(planCode = planCode))
    }

    private fun currentLimits(jwt: String): AccountLimitsDto =
        client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/current/limits").bearerAuth(jwt),
            AccountLimitsDto::class.java,
        )

    private fun limitsOf(accountUid: UUID, auth: String?): AccountLimitsDto {
        val request = HttpRequest.GET<Any>("/v1/accounts/$accountUid/limits")
        auth?.let { request.bearerAuth(it) }
        return client.toBlocking().retrieve(request, AccountLimitsDto::class.java)
    }

    private fun putOverride(accountUid: UUID, body: Any, jwt: String = rootJwt): AccountLimitsOverrideResponseDto =
        client.toBlocking().retrieve(
            HttpRequest.PUT("/v1/accounts/$accountUid/limits/override", body).bearerAuth(jwt),
            AccountLimitsOverrideResponseDto::class.java,
        )

    private fun statusOf(request: MutableHttpRequest<*>): HttpStatus =
        assertThrows<HttpClientResponseException> { client.toBlocking().exchange(request, Any::class.java) }.status

    @Test
    fun limitsFallBackToDefaultsForAccountWithoutBillingState() {
        val owner = createAccountOwner("owner@example.com")
        runBlocking {
            accountBillingStateRepository.deleteByAccountId(accountRepository.findByUid(owner.accountUid!!)!!.id)
        }

        val limits = limitsOf(owner.accountUid!!, rootJwt)

        assertEquals(20, limits.maxUsersPerAccount)
        assertEquals(10, limits.maxRolesPerAccount)
        assertNull(limits.maxCasesPerAccountPerDay)
    }

    @Test
    fun planCodeIsMatchedCaseInsensitively() {
        val owner = createAccountOwner("owner@example.com")
        setPlanCode(owner.accountUid!!, "Enterprise")

        val limits = currentLimits(jwtOf(owner))

        assertEquals(50, limits.maxUsersPerAccount)
        assertEquals(10, limits.maxRolesPerAccount)
    }

    @Test
    fun overrideWinsAndMinusOneMeansUnlimited() {
        val owner = createAccountOwner("owner@example.com")
        setPlanCode(owner.accountUid!!, "enterprise")

        val response = putOverride(
            owner.accountUid!!,
            AccountLimitsOverrideRequestDto(mapOf("maxUsersPerAccount" to -1, "maxRolesPerAccount" to 30), "deal"),
        )

        assertEquals("deal", response.reason)
        assertEquals(mapOf("maxUsersPerAccount" to -1, "maxRolesPerAccount" to 30), response.override)
        assertNull(response.effective.maxUsersPerAccount)
        val limits = currentLimits(jwtOf(owner))
        assertNull(limits.maxUsersPerAccount)
        assertEquals(30, limits.maxRolesPerAccount)
    }

    @Test
    fun deleteOverrideRestoresPlanValues() {
        val owner = createAccountOwner("owner@example.com")
        setPlanCode(owner.accountUid!!, "enterprise")
        putOverride(owner.accountUid!!, AccountLimitsOverrideRequestDto(mapOf("maxUsersPerAccount" to 200), null))

        val deleteResponse = client.toBlocking().exchange(
            HttpRequest.DELETE<Any>("/v1/accounts/${owner.accountUid}/limits/override").bearerAuth(rootJwt),
            Any::class.java,
        )

        assertEquals(HttpStatus.NO_CONTENT, deleteResponse.status)
        assertEquals(50, currentLimits(jwtOf(owner)).maxUsersPerAccount)
        val override = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits/override").bearerAuth(rootJwt),
            AccountLimitsOverrideResponseDto::class.java,
        )
        assertEquals(emptyMap<String, Int>(), override.override)
        assertEquals(50, override.effective.maxUsersPerAccount)
    }

    @Test
    fun overrideEndpointsRequireRootAdmin() {
        val owner = createAccountOwner("owner@example.com")

        val status = statusOf(
            HttpRequest.PUT(
                "/v1/accounts/${owner.accountUid}/limits/override",
                AccountLimitsOverrideRequestDto(mapOf("maxUsersPerAccount" to 200), null),
            ).bearerAuth(jwtOf(owner))
        )

        assertEquals(HttpStatus.UNAUTHORIZED, status)
    }

    @Test
    fun unknownOrInvalidLimitIsRejected() {
        val owner = createAccountOwner("owner@example.com")

        listOf(mapOf("maxBananas" to 1), mapOf("maxUsersPerAccount" to -2)).forEach { limits ->
            val status = statusOf(
                HttpRequest.PUT(
                    "/v1/accounts/${owner.accountUid}/limits/override",
                    AccountLimitsOverrideRequestDto(limits, null),
                ).bearerAuth(rootJwt)
            )
            assertEquals(HttpStatus.BAD_REQUEST, status, limits.toString())
        }
    }

    @Test
    fun accountLimitsByUidRequireAUserToken() {
        val owner = createAccountOwner("owner@example.com")

        assertEquals(HttpStatus.UNAUTHORIZED, statusOf(HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits")))
        assertEquals(
            HttpStatus.UNAUTHORIZED,
            statusOf(HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits").bearerAuth(API_TOKEN)),
        )
        assertEquals(
            HttpStatus.NOT_FOUND,
            statusOf(HttpRequest.GET<Any>("/v1/accounts/${UUID.randomUUID()}/limits").bearerAuth(rootJwt)),
        )
    }

    @Test
    fun accountLimitsByUidWithUserToken() {
        val owner = createAccountOwner("owner@example.com")
        val stranger = createAccountOwner("stranger@example.com")

        assertEquals(20, limitsOf(owner.accountUid!!, jwtOf(owner)).maxUsersPerAccount)
        assertEquals(20, limitsOf(owner.accountUid!!, rootJwt).maxUsersPerAccount)
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits").bearerAuth(jwtOf(stranger))),
        )
    }

    @Test
    fun parentWithManageSubAccountsReadsLimitsOfItsSubAccount() {
        val parent = createAccountOwner("parent@example.com")
        runBlocking {
            val template = roleTemplateRepository.findByRoleName(RoleName.SUB_ACCOUNT_MANAGER)!!
            val account = accountRepository.findByUid(parent.accountUid!!)!!
            val role = roleService.createFromTemplateUidForAccount(template.uid, account.id)
            userRoleRepository.save(
                UserRole(userId = userRepository.findByUid(parent.uid!!)!!.id, roleId = roleRepository.findByUid(role.uid!!)!!.id)
            )
        }
        val subAccount = client.toBlocking().retrieve(
            HttpRequest.POST("/v1/accounts/", AccountDto(accountName = "Sub", appName = AppName.SMILEINSPECTOR)).bearerAuth(jwtOf(parent)),
            AccountDto::class.java,
        )

        assertEquals(20, limitsOf(subAccount.uid!!, jwtOf(parent)).maxUsersPerAccount)
    }

    @Test
    fun usersLimitShowsActiveUsersAndEffectiveMax() {
        val owner = createAccountOwner("owner@example.com")
        val stranger = createAccountOwner("stranger@example.com")
        putOverride(owner.accountUid!!, AccountLimitsOverrideRequestDto(mapOf("maxUsersPerAccount" to 100), null))

        val usersLimit = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits/users").bearerAuth(jwtOf(owner)),
            AccountUsersLimitDto::class.java,
        )

        assertEquals(AccountUsersLimitDto(current = 1, max = 100), usersLimit)
        assertEquals(
            HttpStatus.FORBIDDEN,
            statusOf(HttpRequest.GET<Any>("/v1/accounts/${owner.accountUid}/limits/users").bearerAuth(jwtOf(stranger))),
        )
    }

    @Test
    fun currentAndByUidRoutesDoNotClash() {
        val owner = createAccountOwner("owner@example.com")
        setPlanCode(owner.accountUid!!, "enterprise")

        assertEquals(50, currentLimits(jwtOf(owner)).maxUsersPerAccount)
    }
}
