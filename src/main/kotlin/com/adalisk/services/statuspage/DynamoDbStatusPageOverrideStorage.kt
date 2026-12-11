package com.adalisk.services.statuspage

import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchWriteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteRequest
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import software.amazon.awssdk.services.dynamodb.model.ScanRequest
import software.amazon.awssdk.services.dynamodb.model.WriteRequest
import java.time.Instant

@Singleton
open class DynamoDbStatusPageOverrideStorage(
    private val dynamoDbAsyncClient: DynamoDbAsyncClient,
    @param:Value("\${dynamodb.status-overrides-table-name}") private val tableName: String,
) : StatusPageOverrideStorage {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun findAll(): List<StatusPageOverride> = scanAll().mapNotNull { it.toStatusPageOverride() }

    override suspend fun put(override: StatusPageOverride) {
        val item = buildMap {
            put(CHECK_ID, AttributeValue.fromS(override.checkId))
            put("status", AttributeValue.fromS(override.status.name))
            override.message?.let { put("message", AttributeValue.fromS(it)) }
            put("updatedBy", AttributeValue.fromS(override.updatedBy))
            put("updatedAt", AttributeValue.fromS(override.updatedAt.toString()))
        }
        dynamoDbAsyncClient.putItem(PutItemRequest.builder().tableName(tableName).item(item).build()).await()
    }

    override suspend fun delete(checkId: String) {
        dynamoDbAsyncClient.deleteItem(DeleteItemRequest.builder().tableName(tableName).key(keyOf(checkId)).build()).await()
    }

    override suspend fun deleteAll() {
        scanAll().mapNotNull { it[CHECK_ID]?.s() }.chunked(BATCH_WRITE_LIMIT).forEach { checkIds ->
            val deletes = checkIds.map { WriteRequest.builder().deleteRequest(DeleteRequest.builder().key(keyOf(it)).build()).build() }
            var pending: Map<String, List<WriteRequest>> = mapOf(tableName to deletes)
            while (pending.isNotEmpty()) {
                val response = dynamoDbAsyncClient.batchWriteItem(BatchWriteItemRequest.builder().requestItems(pending).build()).await()
                pending = response.unprocessedItems().orEmpty().filterValues { it.isNotEmpty() }
            }
        }
    }

    private suspend fun scanAll(): List<Map<String, AttributeValue>> {
        val items = mutableListOf<Map<String, AttributeValue>>()
        var exclusiveStartKey: Map<String, AttributeValue>? = null
        do {
            val response = dynamoDbAsyncClient.scan(
                ScanRequest.builder().tableName(tableName).exclusiveStartKey(exclusiveStartKey).build()
            ).await()
            items += response.items().orEmpty()
            exclusiveStartKey = response.lastEvaluatedKey()?.takeIf { it.isNotEmpty() }
        } while (exclusiveStartKey != null)
        return items
    }

    private fun keyOf(checkId: String) = mapOf(CHECK_ID to AttributeValue.fromS(checkId))

    private fun Map<String, AttributeValue>.toStatusPageOverride(): StatusPageOverride? {
        val checkId = this[CHECK_ID]?.s() ?: return null
        val status = StatusPageCheckStatus.entries.firstOrNull { it.name == this["status"]?.s() }
        if (status == null) {
            log.warn("Skipping status override of {} with unknown status {}", checkId, this["status"]?.s())
            return null
        }
        return StatusPageOverride(
            checkId = checkId,
            status = status,
            message = this["message"]?.s(),
            updatedBy = this["updatedBy"]?.s().orEmpty(),
            updatedAt = this["updatedAt"]?.s()?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: Instant.EPOCH,
        )
    }

    private companion object {
        const val CHECK_ID = "checkId"
        const val BATCH_WRITE_LIMIT = 25
    }
}
