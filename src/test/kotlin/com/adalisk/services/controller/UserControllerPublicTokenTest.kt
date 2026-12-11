package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AppName
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.AccountBillingState
import com.adalisk.services.entity.Permission
import com.adalisk.services.dto.BillingPlan
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.PermissionRepository
import com.adalisk.services.repository.RolePermissionRepository
import com.adalisk.services.repository.RoleRepository
import com.adalisk.services.repository.UserGroupRepository
import com.adalisk.services.repository.UserRepository
import com.adalisk.services.repository.UserRoleRepository
import com.adalisk.services.service.CognitoIdentityProviderWrapper
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.annotation.MockBean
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
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.testcontainers.junit.jupiter.Testcontainers
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import java.util.UUID
import java.util.concurrent.CompletableFuture

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class UserControllerPublicTokenTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()
        private const val PUBLIC_TOKEN = "pt-test-token-123"
        private val ACCOUNT_UID = UUID.randomUUID()
        private val CREATED_BY_UID = UUID.randomUUID()
        private const val PERMISSION_CODE = "cms_cases_read"
        private const val ACCOUNT_NAME = "Public Token Test Account"

        init {
            postgresContainer.start()
        }
    }

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var permissionRepository: PermissionRepository

    @Inject
    lateinit var userRepository: UserRepository

    @Inject
    lateinit var roleRepository: RoleRepository

    @Inject
    lateinit var userRoleRepository: UserRoleRepository

    @Inject
    lateinit var rolePermissionRepository: RolePermissionRepository

    @Inject
    lateinit var userGroupRepository: UserGroupRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    private val dynamoDbAsyncClientMock: DynamoDbAsyncClient = mock()

    @MockBean(CognitoIdentityProviderWrapper::class)
    fun cognitoIdentityProviderWrapper(): CognitoIdentityProviderWrapper = mock {
        onBlocking { deleteUser(any()) } doReturn Unit
    }

    @MockBean(DynamoDbAsyncClient::class)
    fun dynamoDbAsyncClient(): DynamoDbAsyncClient = dynamoDbAsyncClientMock

    private fun dynamoTokenResponse(vararg items: Pair<String, String>): CompletableFuture<GetItemResponse> =
        CompletableFuture.completedFuture(
            GetItemResponse.builder()
                .item(items.associate { (k, v) -> k to AttributeValue.builder().s(v).build() })
                .build()
        )

    @BeforeEach
    fun setUp() {
        runBlocking {
            userRoleRepository.deleteAll()
            rolePermissionRepository.deleteAll()
            userGroupRepository.deleteAll()
            roleRepository.deleteAll()
            permissionRepository.deleteAll()
            userRepository.deleteAllExceptDefaultUsers()
            accountBillingStateRepository.deleteAll()
            accountRepository.deleteAllExceptDefaultAccounts()

            val account = accountRepository.save(
                Account(
                    uid = ACCOUNT_UID,
                    accountName = ACCOUNT_NAME,
                    accountOwnerId = null,
                    disabled = false,
                    appName = AppName.SMILEINSPECTOR
                )
            )

            accountBillingStateRepository.save(
                AccountBillingState(
                    accountId = account.id,
                    planCode = BillingPlan.PlanCode.TRIAL,
                    planName = BillingPlan.PlanName.TRIAL,
                    billingPlanStatus = BillingPlanStatus.TRIAL,
                    accessStatus = AccessStatus.ACTIVE,
                    canPerformBillableOperations = true,
                )
            )

            permissionRepository.save(
                Permission(
                    uid = UUID.randomUUID(),
                    name = "Cases Read",
                    code = PERMISSION_CODE,
                    description = "Read cases permission",
                    disabled = false,
                    systemPermission = false
                )
            )
        }

        doReturn(
            dynamoTokenResponse(
                "accountUid" to ACCOUNT_UID.toString(),
                "createdByUid" to CREATED_BY_UID.toString(),
                "permissionsAllowed" to PERMISSION_CODE,
            )
        ).whenever(dynamoDbAsyncClientMock).getItem(any<GetItemRequest>())
    }

    @Test
    fun testGetCurrentUserEffectivePermissionsWithValidPublicToken() {
        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserEffectivePermissionsDto>("/v1/users/current/permissions")
                .header("Authorization", "Bearer $PUBLIC_TOKEN"),
            UserEffectivePermissionsDto::class.java
        )

        assertNotNull(response)
        assertFalse(response.disabled)
        assertEquals(CREATED_BY_UID, response.userUid)
        assertEquals(ACCOUNT_UID, response.accountUid)
        assertEquals(ACCOUNT_NAME, response.accountName)
        assertEquals(1, response.permissions.size)
        assertEquals(PERMISSION_CODE, response.permissions[0].permissionCode)
        assertNotNull(response.permissions[0].permissionUid)
        assertNull(response.additionalRestrictions)
    }

    @Test
    fun testPublicTokenWithoutRestrictionsOmitsAdditionalRestrictions() {
        val json = client.toBlocking().retrieve(
            HttpRequest.GET<String>("/v1/users/current/permissions")
                .header("Authorization", "Bearer $PUBLIC_TOKEN"),
            String::class.java
        )

        assertFalse(json.contains("additionalRestrictions"))
    }

    @Test
    fun testPublicTokenWithCaseCodeAndFilePathsReturnsAdditionalRestrictions() {
        doReturn(
            dynamoTokenResponse(
                "accountUid" to ACCOUNT_UID.toString(),
                "createdByUid" to CREATED_BY_UID.toString(),
                "permissionsAllowed" to PERMISSION_CODE,
                "caseCode" to "CASE-42",
                "filePaths" to "scans/upper.stl,scans/lower.stl",
            )
        ).whenever(dynamoDbAsyncClientMock).getItem(any<GetItemRequest>())

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserEffectivePermissionsDto>("/v1/users/current/permissions")
                .header("Authorization", "Bearer $PUBLIC_TOKEN"),
            UserEffectivePermissionsDto::class.java
        )

        assertNotNull(response.additionalRestrictions)
        val restrictions = response.additionalRestrictions!!
        assertEquals("CASE-42", restrictions["caseCode"])
        assertEquals(listOf("scans/upper.stl", "scans/lower.stl"), restrictions["filePaths"])
    }

    @Test
    fun testPublicTokenWithCaseCodeOnlyOmitsFilePaths() {
        doReturn(
            dynamoTokenResponse(
                "accountUid" to ACCOUNT_UID.toString(),
                "createdByUid" to CREATED_BY_UID.toString(),
                "permissionsAllowed" to PERMISSION_CODE,
                "caseCode" to "CASE-42",
            )
        ).whenever(dynamoDbAsyncClientMock).getItem(any<GetItemRequest>())

        val response = client.toBlocking().retrieve(
            HttpRequest.GET<UserEffectivePermissionsDto>("/v1/users/current/permissions")
                .header("Authorization", "Bearer $PUBLIC_TOKEN"),
            UserEffectivePermissionsDto::class.java
        )

        assertEquals(mapOf("caseCode" to "CASE-42"), response.additionalRestrictions)
        assertTrue(response.permissions.isNotEmpty())
    }

    @Test
    fun testGetCurrentUserEffectivePermissionsWithInvalidPublicTokenReturns401() {
        doReturn(
            dynamoTokenResponse()
        ).whenever(dynamoDbAsyncClientMock).getItem(any<GetItemRequest>())

        val ex = assertThrows<HttpClientResponseException> {
            client.toBlocking().retrieve(
                HttpRequest.GET<UserEffectivePermissionsDto>("/v1/users/current/permissions")
                    .header("Authorization", "Bearer pt-invalid-token"),
                UserEffectivePermissionsDto::class.java
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, ex.status)
    }
}