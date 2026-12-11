package com.adalisk.services.cache

import com.fasterxml.jackson.databind.ObjectMapper
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.*
import org.mockito.kotlin.argumentCaptor
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemResponse
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse

class DynamoDbCacheClientImplTest {

    private lateinit var dynamoDbClient: DynamoDbClient
    private lateinit var objectMapper: ObjectMapper
    private lateinit var cacheClient: DynamoDbCacheClient

    @BeforeEach
    fun setup() {
        dynamoDbClient = mock(DynamoDbClient::class.java)
        objectMapper = ObjectMapper()
        cacheClient = DynamoDbCacheClient(dynamoDbClient)
        cacheClient.jsonMapper = objectMapper
    }

    @Test
    fun testPutItemSuccess() = runTest {
        val id = "test-id"
        val testItem = TestItem("test-value")
        val putItemResponse = PutItemResponse.builder().build()

        `when`(dynamoDbClient.putItem(any(PutItemRequest::class.java))).thenReturn(putItemResponse)

        val result = cacheClient.putItem(id, testItem)
        assertTrue(result)

        val requestCaptor = argumentCaptor<PutItemRequest>()
        verify(dynamoDbClient).putItem(requestCaptor.capture())

        val capturedRequest = requestCaptor.firstValue
        assertEquals(DynamoDbCacheClient.TABLE_NAME, capturedRequest.tableName())

        val item = capturedRequest.item()
        assertEquals(id, item[DynamoDbCacheClient.ID_KEY]?.s())

        val payload = item[DynamoDbCacheClient.PAYLOAD_KEY]?.s()
        assertTrue(payload?.contains("test-value") ?: false)
    }

    @Test
    fun testPutItemWhenExceptionOccurs() = runTest {
        val id = "test-id"
        val testItem = TestItem("test-value")

        `when`(dynamoDbClient.putItem(any(PutItemRequest::class.java)))
            .thenThrow(RuntimeException("Test exception"))
        val result = cacheClient.putItem(id, testItem)
        assertFalse(result)
    }

    @Test
    fun testGetItemSuccessfulReturn() = runTest {
        val id = "test-id"
        val testJson = """{"value":"test-value"}"""

        val itemMap = HashMap<String, AttributeValue>()
        itemMap[DynamoDbCacheClient.ID_KEY] = AttributeValue.fromS(id)
        itemMap[DynamoDbCacheClient.PAYLOAD_KEY] = AttributeValue.fromS(testJson)

        val getItemResponse = GetItemResponse.builder()
            .item(itemMap)
            .build()

        `when`(dynamoDbClient.getItem(any(GetItemRequest::class.java)))
            .thenReturn(getItemResponse)

        val result = cacheClient.getItem(id, TestItem::class.java)
        assertEquals("test-value", result?.value)

        val requestCaptor = argumentCaptor<GetItemRequest>()
        verify(dynamoDbClient).getItem(requestCaptor.capture())

        val capturedRequest = requestCaptor.firstValue
        assertEquals(DynamoDbCacheClient.TABLE_NAME, capturedRequest.tableName())
        assertEquals(id, capturedRequest.key()[DynamoDbCacheClient.ID_KEY]?.s())
    }

    @Test
    fun testGetItemReturnsNullWhenNotFound() = runTest {
        val id = "test-id"
        val getItemResponse = GetItemResponse.builder().build()

        `when`(dynamoDbClient.getItem(any(GetItemRequest::class.java)))
            .thenReturn(getItemResponse)
        val result = cacheClient.getItem(id, TestItem::class.java)
        assertNull(result)
    }

    @Test
    fun testGetItemReturnsNullWhenExceptionOccurs() = runTest {
        val id = "test-id"
        `when`(dynamoDbClient.getItem(any(GetItemRequest::class.java)))
            .thenThrow(RuntimeException("Test exception"))
        val result = cacheClient.getItem(id, TestItem::class.java)
        assertNull(result)
    }

    @Test
    fun testEvictItemRemovesCacheItem() = runTest {
        val id = "test-id"
        val deleteItemResponse = DeleteItemResponse.builder().build()
        `when`(dynamoDbClient.deleteItem(any(DeleteItemRequest::class.java)))
            .thenReturn(deleteItemResponse)
        val result = cacheClient.evictItem(id)
        assertTrue(result)
        val requestCaptor = argumentCaptor<DeleteItemRequest>()
        verify(dynamoDbClient).deleteItem(requestCaptor.capture())
        val capturedRequest = requestCaptor.firstValue
        assertEquals(DynamoDbCacheClient.TABLE_NAME, capturedRequest.tableName())
        assertEquals(id, capturedRequest.key()[DynamoDbCacheClient.ID_KEY]?.s())
    }

    @Test
    fun testEvictItemReturnsFalseOnException() = runTest {
        val id = "test-id"
        `when`(dynamoDbClient.deleteItem(any(DeleteItemRequest::class.java)))
            .thenThrow(RuntimeException("Test exception"))
        val result = cacheClient.evictItem(id)
        assertFalse(result)
    }

    @Test
    fun testBulkEvictShouldRemoveMultipleCacheItems() = runTest {
        val ids = listOf("id1", "id2", "id3")
        val batchWriteItemResponse = BatchWriteItemResponse.builder().build()
        `when`(dynamoDbClient.batchWriteItem(any(BatchWriteItemRequest::class.java)))
            .thenReturn(batchWriteItemResponse)
        val result = cacheClient.bulkEvict(ids)
        assertTrue(result)

        val requestCaptor = argumentCaptor<BatchWriteItemRequest>()
        verify(dynamoDbClient).batchWriteItem(requestCaptor.capture())
        val capturedRequest = requestCaptor.firstValue
        val writeRequests = capturedRequest.requestItems()[DynamoDbCacheClient.TABLE_NAME]
        assertEquals(3, writeRequests?.size)
    }

    @Test
    fun testBulkEvictReturnsFalseForEmptyParameters() = runTest {
        val ids = emptyList<String>()
        val result = cacheClient.bulkEvict(ids)
        assertTrue(result)
    }

    @Test
    fun testBulkEvictReturnsFalseOnException() = runTest {
        val ids = listOf("id1", "id2", "id3")
        `when`(dynamoDbClient.batchWriteItem(any(BatchWriteItemRequest::class.java)))
            .thenThrow(RuntimeException("Test exception"))
        val result = cacheClient.bulkEvict(ids)
        assertFalse(result)
    }

    @Test
    fun bulkEvictShouldChunkItemsForMoreThan25Times() = runTest {
        val ids = (1..30).map { "id$it" }
        val batchWriteItemResponse = BatchWriteItemResponse.builder().build()
        `when`(dynamoDbClient.batchWriteItem(any(BatchWriteItemRequest::class.java)))
            .thenReturn(batchWriteItemResponse)
        val result = cacheClient.bulkEvict(ids)
        assertTrue(result)

        // Verify batchWriteItem was called exactly 2 times (for 25 items and 5 items)
        verify(dynamoDbClient, org.mockito.Mockito.times(2)).batchWriteItem(any(BatchWriteItemRequest::class.java))
    }

    data class TestItem(val value: String = "") {
        constructor() : this("")
    }
}