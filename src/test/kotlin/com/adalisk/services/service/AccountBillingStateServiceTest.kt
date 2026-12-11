package com.adalisk.services.service

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.AccountBillingSnapshotMessage
import com.adalisk.services.dto.AppName
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.Account
import com.adalisk.services.entity.BillingPlanStatus
import com.adalisk.services.entity.LastPaymentStatus
import com.adalisk.services.exceptions.AccountNotFoundException
import com.adalisk.services.repository.AccountBillingStateRepository
import com.adalisk.services.repository.AccountRepository
import com.fasterxml.jackson.databind.ObjectMapper
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class AccountBillingStateServiceTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    lateinit var accountBillingStateService: AccountBillingStateService

    @Inject
    lateinit var accountRepository: AccountRepository

    @Inject
    lateinit var accountBillingStateRepository: AccountBillingStateRepository

    @Inject
    lateinit var objectMapper: ObjectMapper

    private lateinit var account: Account

    @BeforeEach
    fun setup() = runBlocking {
        accountBillingStateRepository.deleteAll()
        accountRepository.deleteAllExceptDefaultAccounts()

        account = accountRepository.save(
            Account(
                uid = UUID.randomUUID(),
                accountName = "Billing Test Account",
                accountOwnerId = null,
                disabled = false,
                appName = AppName.SMILEINSPECTOR,
            )
        )
    }

    @Test
    fun snapshotMessageCreatesThenUpdatesBillingState() = runBlocking {
        val initialExpiry = OffsetDateTime.of(2026, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC)
        val initialJson = """
            {
              "accountUid": "${account.uid}",
              "planCode": "trial_30d",
              "planName": "Trial 30 days",
              "planExpiryDate": "$initialExpiry",
              "billingPlanStatus": "TRIAL",
              "accessStatus": "ACTIVE",
              "canPerformBillableOperations": true,
              "balanceSnapshot": "12.50",
              "updatedAt": "2026-04-29T10:00:00Z",
              "lastPaymentStatus": "SUCCESSFUL"
            }
        """.trimIndent()

        val initialMessage = objectMapper.readValue(initialJson, AccountBillingSnapshotMessage::class.java)
        accountBillingStateService.applySnapshot(initialMessage)

        val afterInsert = accountBillingStateRepository.findByAccountId(account.id)
        assertNotNull(afterInsert)
        assertEquals("trial_30d", afterInsert!!.planCode)
        assertEquals("Trial 30 days", afterInsert.planName)
        assertEquals(initialExpiry.toInstant(), afterInsert.planExpiryDate?.toInstant())
        assertEquals(BillingPlanStatus.TRIAL, afterInsert.billingPlanStatus)
        assertEquals(AccessStatus.ACTIVE, afterInsert.accessStatus)
        assertEquals(true, afterInsert.canPerformBillableOperations)
        assertEquals(0, BigDecimal("12.50").compareTo(afterInsert.balanceSnapshot))
        assertEquals(LastPaymentStatus.SUCCESSFUL, afterInsert.lastPaymentStatus)
        assertEquals(1L, accountBillingStateRepository.count())

        val createdWhen = afterInsert.createdWhen

        val updateJson = """
            {
              "accountUid": "${account.uid}",
              "planCode": null,
              "planExpiryDate": null,
              "billingPlanStatus": "CANCELLED",
              "accessStatus": "INACTIVE",
              "canPerformBillableOperations": false,
              "balanceSnapshot": "0",
              "updatedAt": "2026-05-01T12:00:00Z"
            }
        """.trimIndent()

        val updateMessage = objectMapper.readValue(updateJson, AccountBillingSnapshotMessage::class.java)
        accountBillingStateService.applySnapshot(updateMessage)

        val afterUpdate = accountBillingStateRepository.findByAccountId(account.id)
        assertNotNull(afterUpdate)
        assertEquals("pay_as_you_go", afterUpdate!!.planCode)
        assertEquals("Pay As You Go", afterUpdate.planName)
        assertNull(afterUpdate.planExpiryDate)
        assertEquals(BillingPlanStatus.CANCELLED, afterUpdate.billingPlanStatus)
        assertEquals(AccessStatus.INACTIVE, afterUpdate.accessStatus)
        assertEquals(false, afterUpdate.canPerformBillableOperations)
        assertEquals(0, BigDecimal.ZERO.compareTo(afterUpdate.balanceSnapshot))
        assertNull(afterUpdate.lastPaymentStatus)
        assertEquals(createdWhen.toInstant(), afterUpdate.createdWhen.toInstant())
        assertEquals(1L, accountBillingStateRepository.count())
    }

    @Test
    fun unrecognizedLastPaymentStatusIsStoredAsNull() = runBlocking {
        val failedMessage = objectMapper.readValue(snapshotJson("FAILED"), AccountBillingSnapshotMessage::class.java)
        accountBillingStateService.applySnapshot(failedMessage)
        assertEquals(LastPaymentStatus.FAILED, accountBillingStateRepository.findByAccountId(account.id)?.lastPaymentStatus)

        val garbageMessage = objectMapper.readValue(snapshotJson("PENDING"), AccountBillingSnapshotMessage::class.java)
        accountBillingStateService.applySnapshot(garbageMessage)
        assertNull(accountBillingStateRepository.findByAccountId(account.id)?.lastPaymentStatus)
    }

    private fun snapshotJson(lastPaymentStatus: String) = """
        {
          "accountUid": "${account.uid}",
          "planCode": "pay_as_you_go",
          "planName": "Pay As You Go",
          "planExpiryDate": null,
          "billingPlanStatus": "ACTIVE",
          "accessStatus": "ACTIVE",
          "canPerformBillableOperations": true,
          "balanceSnapshot": "50",
          "updatedAt": "2026-06-04T08:13:04Z",
          "lastPaymentStatus": "$lastPaymentStatus"
        }
    """.trimIndent()

    @Test
    fun applySnapshotThrowsAndPersistsNothingWhenAccountNotFound() = runBlocking {
        val json = """
            {
              "accountUid": "${UUID.randomUUID()}",
              "planCode": "pay_as_you_go",
              "planName": "Pay As You Go",
              "planExpiryDate": null,
              "billingPlanStatus": "ACTIVE",
              "accessStatus": "ACTIVE",
              "canPerformBillableOperations": true,
              "balanceSnapshot": "50",
              "updatedAt": "2026-06-04T08:13:04Z"
            }
        """.trimIndent()
        val message = objectMapper.readValue(json, AccountBillingSnapshotMessage::class.java)

        assertThrows<AccountNotFoundException> {
            runBlocking { accountBillingStateService.applySnapshot(message) }
        }
        assertEquals(0L, accountBillingStateRepository.count())
    }
}
