package com.adalisk.services.cache

import com.adalisk.services.util.withIoAndMdc
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.WriteRequest
import java.time.Instant

@Singleton
class DynamoDbCacheClient(private val dynamoDbClient: DynamoDbClient) : CacheClient {

    companion object {
        const val TABLE_NAME = "ums-cache"
        const val ID_KEY = "id"
        const val PAYLOAD_KEY = "payload"
        const val TTL_KEY = "expires_at"
        private const val HEALTH_CHECK_ID = "health-check"
    }

    private val log = LoggerFactory.getLogger(javaClass)

    @Inject
    lateinit var jsonMapper: ObjectMapper

    override suspend fun <T : Any> putItem(id: String, item: T, ttl: Long): Boolean = withIoAndMdc {
        try {
            val json = jsonMapper.writeValueAsString(item)
            val ttlSeconds = Instant.now().epochSecond + ttl

            val dynamoItem = mapOf(
                ID_KEY to AttributeValue.fromS(id),
                PAYLOAD_KEY to AttributeValue.fromS(json),
                TTL_KEY to AttributeValue.fromN(ttlSeconds.toString())
            )

            val request = PutItemRequest.builder()
                .tableName(TABLE_NAME)
                .item(dynamoItem)
                .build()

            dynamoDbClient.putItem(request)
            log.info("Item added to cache with id: $id")
            true
        } catch (e: Exception) {
            log.error("Error adding item to cache: ${e.message}")
            false
        }
    }

    override suspend fun <T : Any> getItem(id: String, clazz: Class<T>): T? = withIoAndMdc {
        try {
            val request = GetItemRequest.builder()
                .tableName(TABLE_NAME)
                .key(mapOf(ID_KEY to AttributeValue.fromS(id)))
                .build()

            val response = dynamoDbClient.getItem(request)
            val item = response.item()

            if (item != null && item.containsKey(PAYLOAD_KEY)) {
                val json = item[PAYLOAD_KEY]?.s()
                if (json != null) {
                    log.debug("Item found in DB with id: $id - payload: $json")
                    return@withIoAndMdc jsonMapper.readValue(json, clazz)
                }
            }
            log.info("Item not found in cache with id: $id")
            null
        } catch (e: Exception) {
            log.error("Error getting item from cache: ${e.message}")
            null
        }
    }

    override suspend fun ping(): Unit = withIoAndMdc {
        val request = GetItemRequest.builder()
            .tableName(TABLE_NAME)
            .key(mapOf(ID_KEY to AttributeValue.fromS(HEALTH_CHECK_ID)))
            .build()
        dynamoDbClient.getItem(request)
    }

    override suspend fun evictItem(id: String): Boolean = withIoAndMdc {
        try {
            val request = DeleteItemRequest.builder()
                .tableName(TABLE_NAME)
                .key(mapOf(ID_KEY to AttributeValue.fromS(id)))
                .build()

            dynamoDbClient.deleteItem(request)
            log.info("Item evicted from cache with id: $id")
            true
        } catch (e: Exception) {
            log.error("Error clearing items from cache: ${e.message}")
            false
        }
    }

    override suspend fun bulkEvict(ids: List<String>): Boolean = withIoAndMdc {
        try {
            if (ids.isEmpty()) {
                return@withIoAndMdc true
            }

            val writeRequests = ids.map { id ->
                WriteRequest.builder()
                    .deleteRequest(
                        DeleteRequest.builder()
                            .key(mapOf(ID_KEY to AttributeValue.fromS(id)))
                            .build()
                    )
                    .build()
            }

            val chunkedRequests = writeRequests.chunked(25)

            chunkedRequests.forEach { chunk ->
                val request = BatchWriteItemRequest.builder()
                    .requestItems(mapOf(TABLE_NAME to chunk))
                    .build()

                dynamoDbClient.batchWriteItem(request)
            }

            log.info("Bulk evicted ${ids.size} items from cache")
            true
        } catch (e: Exception) {
            log.error("Error bulk evicting items from cache: ${e.message}")
            false
        }
    }
}