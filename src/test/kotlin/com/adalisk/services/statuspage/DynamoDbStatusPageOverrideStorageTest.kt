package com.adalisk.services.statuspage

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemResponse
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse
import software.amazon.awssdk.services.dynamodb.model.ScanRequest
import software.amazon.awssdk.services.dynamodb.model.ScanResponse
import java.time.Instant
import java.util.concurrent.CompletableFuture

class DynamoDbStatusPageOverrideStorageTest {

    private val table = "status-overrides-test"
    private val client = mock<DynamoDbAsyncClient>()
    private val storage = DynamoDbStatusPageOverrideStorage(client, table)
    private val updatedAt = Instant.parse("2026-11-29T12:40:00Z")

    private fun item(checkId: String, status: String) = mapOf(
        "checkId" to AttributeValue.fromS(checkId),
        "status" to AttributeValue.fromS(status),
        "updatedBy" to AttributeValue.fromS("admin@example.com"),
        "updatedAt" to AttributeValue.fromS(updatedAt.toString()),
    )

    private fun scanResponse(items: List<Map<String, AttributeValue>>) =
        CompletableFuture.completedFuture(ScanResponse.builder().items(items).build())

    @Test
    fun putWritesAllAttributesAndOmitsMissingMessage() = runBlocking {
        whenever(client.putItem(any<PutItemRequest>()))
            .thenReturn(CompletableFuture.completedFuture(PutItemResponse.builder().build()))

        storage.put(StatusPageOverride("cases-api", StatusPageCheckStatus.OUT_OF_SERVICE, null, "admin@example.com", updatedAt))

        val captor = argumentCaptor<PutItemRequest>()
        verify(client).putItem(captor.capture())
        val item = captor.firstValue.item()
        assertEquals(table, captor.firstValue.tableName())
        assertEquals("cases-api", item.getValue("checkId").s())
        assertEquals("OUT_OF_SERVICE", item.getValue("status").s())
        assertEquals("admin@example.com", item.getValue("updatedBy").s())
        assertEquals("2026-11-29T12:40:00Z", item.getValue("updatedAt").s())
        assertFalse(item.containsKey("message"))
    }

    @Test
    fun findAllMapsItemsAndSkipsUnknownStatuses() = runBlocking {
        val withMessage = item("cases-api", "PARTIALLY_AVAILABLE") + ("message" to AttributeValue.fromS("Slow uploads"))
        whenever(client.scan(any<ScanRequest>())).thenReturn(scanResponse(listOf(withMessage, item("portal", "BROKEN"))))

        val overrides = storage.findAll()

        assertEquals(
            listOf(
                StatusPageOverride("cases-api", StatusPageCheckStatus.PARTIALLY_AVAILABLE, "Slow uploads", "admin@example.com", updatedAt),
            ),
            overrides,
        )
    }

    @Test
    fun findAllKeepsOverridesWithMalformedTimestamp() = runBlocking {
        val malformed = item("cases-api", "OUT_OF_SERVICE") + ("updatedAt" to AttributeValue.fromS("yesterday"))
        whenever(client.scan(any<ScanRequest>())).thenReturn(scanResponse(listOf(malformed)))

        val overrides = storage.findAll()

        assertEquals(listOf("cases-api"), overrides.map { it.checkId })
        assertEquals(Instant.EPOCH, overrides.single().updatedAt)
    }

    @Test
    fun deleteAllRemovesEveryKeyInBatchesOf25() = runBlocking {
        val items = (1..30).map { item("check-$it", "OPERATIONAL") }
        whenever(client.scan(any<ScanRequest>())).thenReturn(scanResponse(items))
        whenever(client.batchWriteItem(any<BatchWriteItemRequest>()))
            .thenReturn(CompletableFuture.completedFuture(BatchWriteItemResponse.builder().build()))

        storage.deleteAll()

        val captor = argumentCaptor<BatchWriteItemRequest>()
        verify(client, times(2)).batchWriteItem(captor.capture())
        val deletedKeys = captor.allValues.flatMap { request ->
            request.requestItems().getValue(table).map { it.deleteRequest().key().getValue("checkId").s() }
        }
        assertEquals(items.map { it.getValue("checkId").s() }, deletedKeys)
    }
}
