package com.adalisk.services.limits

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture

class DynamoDbAccountLimitsStorageTest {

    private val table = "account-limits-test"
    private val client = mock<DynamoDbAsyncClient>()
    private val storage = DynamoDbAccountLimitsStorage(client, table)
    private val accountUid = UUID.randomUUID()

    private fun item(scope: String, limits: Map<String, Int>) = mapOf(
        "scope" to AttributeValue.fromS(scope),
        "limits" to AttributeValue.fromM(limits.mapValues { AttributeValue.fromN(it.value.toString()) }),
    )

    private fun batchResponse(vararg items: Map<String, AttributeValue>) =
        CompletableFuture.completedFuture(
            BatchGetItemResponse.builder().responses(mapOf(table to items.toList())).build()
        )

    private fun requestedScopes(request: BatchGetItemRequest) =
        request.requestItems().getValue(table).keys().map { it.getValue("scope").s() }

    @Test
    fun getLayersRequestsAccountNormalizedPlanAndDefaultInOneBatch() = runBlocking {
        whenever(client.batchGetItem(any<BatchGetItemRequest>())).thenReturn(batchResponse())

        storage.getLayers(accountUid, " Enterprise ")

        val captor = argumentCaptor<BatchGetItemRequest>()
        verify(client).batchGetItem(captor.capture())
        assertEquals(
            setOf("ACCOUNT#$accountUid", "PLAN#enterprise", "DEFAULT"),
            requestedScopes(captor.firstValue).toSet(),
        )
    }

    @Test
    fun getLayersMapsItemsInPriorityOrderAndIgnoresUnknownKeys() = runBlocking {
        whenever(client.batchGetItem(any<BatchGetItemRequest>())).thenReturn(
            batchResponse(
                item("DEFAULT", mapOf("maxUsersPerAccount" to 20, "futureLimit" to 7)),
                item("ACCOUNT#$accountUid", mapOf("maxUsersPerAccount" to -1)),
            )
        )

        val layers = storage.getLayers(accountUid, "enterprise")

        assertEquals(
            listOf(
                mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to -1),
                emptyMap(),
                mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 20),
            ),
            layers,
        )
    }

    @Test
    fun getLayersWithoutPlanSkipsPlanKey() = runBlocking {
        whenever(client.batchGetItem(any<BatchGetItemRequest>())).thenReturn(batchResponse())

        val layers = storage.getLayers(accountUid, null)

        val captor = argumentCaptor<BatchGetItemRequest>()
        verify(client).batchGetItem(captor.capture())
        assertEquals(setOf("ACCOUNT#$accountUid", "DEFAULT"), requestedScopes(captor.firstValue).toSet())
        assertEquals(3, layers.size)
    }

    @Test
    fun putOverrideWritesLimitsMapAndMetadata() = runBlocking {
        whenever(client.putItem(any<PutItemRequest>()))
            .thenReturn(CompletableFuture.completedFuture(PutItemResponse.builder().build()))
        val updatedBy = UUID.randomUUID()
        val updatedAt = Instant.parse("2026-11-16T10:00:00Z")

        storage.putOverride(
            accountUid,
            AccountLimitsOverride(mapOf(AccountLimit.MAX_USERS_PER_ACCOUNT to 200), updatedBy, updatedAt, "deal"),
        )

        val captor = argumentCaptor<PutItemRequest>()
        verify(client).putItem(captor.capture())
        val item = captor.firstValue.item()
        assertEquals(table, captor.firstValue.tableName())
        assertEquals("ACCOUNT#$accountUid", item.getValue("scope").s())
        assertEquals("200", item.getValue("limits").m().getValue("maxUsersPerAccount").n())
        assertEquals(updatedBy.toString(), item.getValue("updatedBy").s())
        assertEquals("2026-11-16T10:00:00Z", item.getValue("updatedAt").s())
        assertEquals("deal", item.getValue("reason").s())
    }

    @Test
    fun getOverrideReturnsNullWhenMissing() = runBlocking {
        whenever(client.getItem(any<GetItemRequest>()))
            .thenReturn(CompletableFuture.completedFuture(GetItemResponse.builder().build()))

        assertNull(storage.getOverride(accountUid))
    }
}
