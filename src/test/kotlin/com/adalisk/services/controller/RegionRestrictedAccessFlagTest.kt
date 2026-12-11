package com.adalisk.services.controller

import com.adalisk.services.auth.Permission
import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.RegionRestrictedAccessUpdateDto
import com.adalisk.services.dto.UserDto
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.User
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountHierarchyRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.GroupRoleRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.AccountService.Companion.DEFAULT_ACCOUNT_OWNER_ID
import com.adalisk.services.utils.UserGeneratorForSecurityPass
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
class RegionRestrictedAccessFlagTest {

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
    lateinit var userGeneratorForSecurityPass: UserGeneratorForSecurityPass

    private lateinit var rootAccount: Account
    private lateinit var unrestrictedRoot: User
    private lateinit var restrictedRoot: User
    private lateinit var plainUser: User
    private lateinit var accountAdmin: User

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
        unrestrictedRoot = userGeneratorForSecurityPass.createUserWithAdminPermissions(rootAccount)
        restrictedRoot = userGeneratorForSecurityPass.createRootAdmin(
            rootAccount, UUID.randomUUID(), "restricted@example.com", regionRestrictedAccess = true,
        )
        plainUser = userGeneratorForSecurityPass.createUserWithPermission(
            rootAccount, UUID.randomUUID(), "plain@example.com", Permission.CASES_READ,
        )
        accountAdmin = userGeneratorForSecurityPass.createUserWithPermission(
            rootAccount, UUID.randomUUID(), "admin@example.com", Permission.ACCOUNT_ADMIN,
        )
        Unit
    }

    private fun jwtOf(user: User) = userGeneratorForSecurityPass.generateTestJwt(sub = user.uid.toString())

    private fun setFlag(caller: User, target: User, value: Boolean): UserDto =
        client.toBlocking().retrieve(
            HttpRequest.PUT(
                "/v1/users/${target.uid}/region-restricted-access",
                RegionRestrictedAccessUpdateDto(regionRestrictedAccess = value),
            ).bearerAuth(jwtOf(caller)),
            UserDto::class.java,
        )

    private fun storedFlag(user: User): Boolean = runBlocking { userRepository.findByUid(user.uid)!!.regionRestrictedAccess }

    @Test
    fun unrestrictedRootSetsFlag() {
        val result = setFlag(unrestrictedRoot, plainUser, true)

        assertTrue(result.regionRestrictedAccess)
        val fetched = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/${plainUser.uid}").bearerAuth(jwtOf(unrestrictedRoot)),
            UserDto::class.java,
        )
        assertTrue(fetched.regionRestrictedAccess)
    }

    @Test
    fun unrestrictedRootClearsFlag() {
        setFlag(unrestrictedRoot, restrictedRoot, false)

        assertFalse(storedFlag(restrictedRoot))
    }

    @Test
    fun restrictedRootCannotChangeFlagOfOthers() {
        val e = assertThrows<HttpClientResponseException> { setFlag(restrictedRoot, plainUser, true) }

        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertFalse(storedFlag(plainUser))
    }

    @Test
    fun restrictedRootCannotClearOwnFlag() {
        val e = assertThrows<HttpClientResponseException> { setFlag(restrictedRoot, restrictedRoot, false) }

        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertTrue(storedFlag(restrictedRoot))
    }

    @Test
    fun accountAdminCannotChangeFlag() {
        val e = assertThrows<HttpClientResponseException> { setFlag(accountAdmin, plainUser, true) }

        assertTrue(e.status == HttpStatus.FORBIDDEN || e.status == HttpStatus.UNAUTHORIZED)
        assertFalse(storedFlag(plainUser))
    }

    @Test
    fun permissionsEndpointReportsFlag() {
        val permissions = client.toBlocking().retrieve(
            HttpRequest.GET<Any>("/v1/users/current/permissions").bearerAuth(jwtOf(restrictedRoot)),
            UserEffectivePermissionsDto::class.java,
        )

        assertTrue(permissions.regionRestrictedAccess)
    }
}
