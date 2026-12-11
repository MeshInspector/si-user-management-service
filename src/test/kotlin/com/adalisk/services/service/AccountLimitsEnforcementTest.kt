package com.adalisk.services.service

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.GroupDto
import com.adalisk.services.dto.LimitExceededResponseDto
import com.adalisk.services.dto.RegisterUserDto
import com.adalisk.services.dto.RoleDto
import com.adalisk.services.dto.UpdateUserDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserStatusUpdateDto
import com.adalisk.services.entity.Account
import com.adalisk.services.limits.AccountLimit
import com.adalisk.services.limits.InMemoryAccountLimitsStorage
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
import io.micronaut.data.connection.jdbc.advice.DelegatingDataSource
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID
import javax.sql.DataSource

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class AccountLimitsEnforcementTest {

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

    @Inject
    lateinit var limitsStorage: InMemoryAccountLimitsStorage

    @Inject
    lateinit var dataSource: DataSource

    private val rootJwt get() = userGeneratorForSecurityPass.generateTestJwt()

    @BeforeEach
    fun setUp() = runBlocking {
        accountHierarchyRepository.deleteAll()
        userRoleRepository.deleteAll()
        userGroupRepository.deleteAll()
        groupRoleRepository.deleteAll()
        groupRepository.deleteAll()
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
        Unit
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

    private fun accountIdOf(user: UserDto) = runBlocking { accountRepository.findByUid(user.accountUid!!)!!.id }

    private fun createGroupRequest(user: UserDto, name: String) =
        HttpRequest.POST("/v1/groups/", GroupDto(name = name, accountUid = user.accountUid!!))

    private fun registerRequest(accountUid: UUID, email: String, uid: UUID = UUID.randomUUID()) =
        HttpRequest.POST(
            "/v1/users/actions/register",
            RegisterUserDto(
                email = email,
                appName = AppName.SMILEINSPECTOR,
                accountUid = accountUid,
                uid = uid,
                username = email,
            ),
        ).bearerAuth(API_TOKEN)

    private fun limitExceeded(request: MutableHttpRequest<*>): LimitExceededResponseDto {
        val exception = assertThrows<HttpClientResponseException> { client.toBlocking().exchange(request, Any::class.java) }
        assertEquals(HttpStatus.CONFLICT, exception.status)
        return exception.response.getBody(LimitExceededResponseDto::class.java).get()
    }

    private fun limitGroups(max: Int) = limitsStorage.setDefault(mapOf(AccountLimit.MAX_GROUPS_PER_ACCOUNT to max))

    @Test
    fun adminCannotCreateGroupOverLimit() {
        val owner = createAccountOwner("owner@example.com")
        limitGroups(2)
        repeat(2) { client.toBlocking().exchange(createGroupRequest(owner, "Group $it").bearerAuth(jwtOf(owner)), Any::class.java) }

        val body = limitExceeded(createGroupRequest(owner, "Group 3").bearerAuth(jwtOf(owner)))

        assertEquals("LIMIT_EXCEEDED", body.code)
        assertEquals("maxGroupsPerAccount", body.limit)
        assertEquals(2, body.max)
        assertEquals(2L, body.current)
        assertEquals(2L, runBlocking { groupRepository.countByAccountId(accountIdOf(owner)) })
    }

    @Test
    fun rootAdminBypassesLimits() {
        val owner = createAccountOwner("owner@example.com")
        limitGroups(0)

        val response = client.toBlocking().exchange(createGroupRequest(owner, "Root group").bearerAuth(rootJwt), Any::class.java)

        assertEquals(HttpStatus.OK, response.status)
    }

    @Test
    fun templateRolesAtAccountCreationAreNotBlockedButManualRolesAre() {
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_ROLES_PER_ACCOUNT to 0))

        val owner = createAccountOwner("owner@example.com")

        val body = limitExceeded(
            HttpRequest.POST("/v1/roles/", RoleDto(name = "Custom", accountUid = owner.accountUid!!)).bearerAuth(jwtOf(owner))
        )
        assertEquals("maxRolesPerAccount", body.limit)
    }

    @Test
    fun serviceUsersAreNotCounted() {
        val owner = createAccountOwner("owner@example.com")
        client.toBlocking().exchange(
            HttpRequest.POST("/v1/accounts/current/api-integrations", mapOf("name" to "Zapier")).bearerAuth(jwtOf(owner)),
            Any::class.java,
        )
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 2))

        val response = client.toBlocking().exchange(registerRequest(owner.accountUid!!, "second@example.com"), Any::class.java)

        assertEquals(HttpStatus.OK, response.status)
    }

    @Test
    fun anonymousRegistrationIntoFullAccountIsRejectedWithoutCreatingTheUser() {
        val owner = createAccountOwner("owner@example.com")
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 1))
        val uid = UUID.randomUUID()

        val body = limitExceeded(registerRequest(owner.accountUid!!, "second@example.com", uid))

        assertEquals("maxUsersPerAccount", body.limit)
        assertNull(runBlocking { userRepository.findByUid(uid) })
    }

    private fun registerDisabledUser(owner: UserDto, email: String): UUID {
        val uid = UUID.randomUUID()
        client.toBlocking().exchange(registerRequest(owner.accountUid!!, email, uid), Any::class.java)
        client.toBlocking().exchange(statusRequest(uid, enabled = false).bearerAuth(jwtOf(owner)), Any::class.java)
        return uid
    }

    private fun statusRequest(uid: UUID, enabled: Boolean) =
        HttpRequest.PATCH("/v1/users/$uid", UserStatusUpdateDto(enabled = enabled))

    @Test
    fun disabledUsersAreNotCounted() {
        val owner = createAccountOwner("owner@example.com")
        registerDisabledUser(owner, "disabled@example.com")
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 2))

        val response = client.toBlocking().exchange(registerRequest(owner.accountUid!!, "second@example.com"), Any::class.java)

        assertEquals(HttpStatus.OK, response.status)
    }

    @Test
    fun enablingUserInFullAccountIsRejected() {
        val owner = createAccountOwner("owner@example.com")
        val disabledUid = registerDisabledUser(owner, "disabled@example.com")
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 1))

        val patchBody = limitExceeded(statusRequest(disabledUid, enabled = true).bearerAuth(jwtOf(owner)))
        val putBody = limitExceeded(
            HttpRequest.PUT(
                "/v1/users/$disabledUid",
                UpdateUserDto(firstName = "Disabled", lastName = "User", disabled = false),
            ).bearerAuth(jwtOf(owner))
        )

        assertEquals("maxUsersPerAccount", patchBody.limit)
        assertEquals(1L, patchBody.current)
        assertEquals("maxUsersPerAccount", putBody.limit)
        assertTrue(runBlocking { userRepository.findByUid(disabledUid)!!.disabled })
    }

    @Test
    fun enablingUserWithinLimitIsAllowed() {
        val owner = createAccountOwner("owner@example.com")
        val disabledUid = registerDisabledUser(owner, "disabled@example.com")
        limitsStorage.setDefault(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 2))

        val response = client.toBlocking().exchange(statusRequest(disabledUid, enabled = true).bearerAuth(jwtOf(owner)), Any::class.java)

        assertEquals(HttpStatus.OK, response.status)
    }

    @Test
    fun concurrentCreationsRespectTheLimit() {
        val owner = createAccountOwner("owner@example.com")
        limitGroups(1)
        val jwt = jwtOf(owner)

        val statuses = runBlocking {
            (1..2).map { index ->
                async(Dispatchers.IO) {
                    runCatching {
                        client.toBlocking().exchange(createGroupRequest(owner, "Parallel $index").bearerAuth(jwt), Any::class.java).status
                    }.getOrElse { (it as HttpClientResponseException).status }
                }
            }.awaitAll()
        }

        assertEquals(setOf(HttpStatus.OK, HttpStatus.CONFLICT), statuses.toSet())
        assertEquals(1L, runBlocking { groupRepository.countByAccountId(accountIdOf(owner)) })
    }

    @Test
    fun unlimitedCreationDoesNotWaitForTheAccountRowLock() {
        val owner = createAccountOwner("owner@example.com")
        val accountId = accountIdOf(owner)
        val jwt = jwtOf(owner)

        DelegatingDataSource.unwrapDataSource(dataSource).connection.use { connection ->
            connection.autoCommit = false
            connection.prepareStatement("SELECT id FROM accounts WHERE id = ? FOR NO KEY UPDATE").use {
                it.setLong(1, accountId)
                it.executeQuery().close()
            }
            try {
                val status = runBlocking {
                    withTimeoutOrNull(5_000) {
                        async(Dispatchers.IO) {
                            client.toBlocking().exchange(createGroupRequest(owner, "Unlimited").bearerAuth(jwt), Any::class.java).status
                        }.await()
                    }
                }
                assertEquals(HttpStatus.OK, status)
            } finally {
                connection.rollback()
            }
        }
    }

    @Test
    fun storageFailureDoesNotBlockCreation() {
        val owner = createAccountOwner("owner@example.com")
        limitGroups(0)
        limitsStorage.failWith = RuntimeException("DynamoDB is down")

        val response = client.toBlocking().exchange(createGroupRequest(owner, "Group").bearerAuth(jwtOf(owner)), Any::class.java)

        assertEquals(HttpStatus.OK, response.status)
    }
}
