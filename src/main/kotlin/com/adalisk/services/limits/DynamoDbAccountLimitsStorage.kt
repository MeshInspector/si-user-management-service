package com.adalisk.services.limits

import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest
import java.time.Instant
import java.util.UUID

@Singleton
open class DynamoDbAccountLimitsStorage(
    private val dynamoDbAsyncClient: DynamoDbAsyncClient,
    @param:Value("\${dynamodb.account-limits-table-name}") private val tableName: String,
) : AccountLimitsStorage {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun getLayers(accountUid: UUID, planCode: String?): List<LimitLayer> {
        val scopes = listOf(accountScope(accountUid), planCode?.let { planScope(it) }, DEFAULT_SCOPE)
        val items = batchGet(scopes.filterNotNull()).associateBy { it["scope"]?.s() }
        return scopes.map { scope -> scope?.let { items[it] }?.toLimitLayer() ?: emptyMap() }
    }

    override suspend fun getOverride(accountUid: UUID): AccountLimitsOverride? {
        val request = GetItemRequest.builder()
            .tableName(tableName)
            .key(keyOf(accountScope(accountUid)))
            .build()
        val item = dynamoDbAsyncClient.getItem(request).await().item()
        if (item.isNullOrEmpty()) return null
        return AccountLimitsOverride(
            limits = item.toLimitLayer(),
            updatedBy = item["updatedBy"]?.s()?.let(UUID::fromString),
            updatedAt = item["updatedAt"]?.s()?.let(Instant::parse),
            reason = item["reason"]?.s(),
        )
    }

    override suspend fun putOverride(accountUid: UUID, override: AccountLimitsOverride) {
        val item = buildMap {
            put("scope", AttributeValue.fromS(accountScope(accountUid)))
            put("limits", AttributeValue.fromM(override.limits.entries.associate { (limit, value) ->
                limit.key to AttributeValue.fromN(value.toString())
            }))
            override.updatedBy?.let { put("updatedBy", AttributeValue.fromS(it.toString())) }
            override.updatedAt?.let { put("updatedAt", AttributeValue.fromS(it.toString())) }
            override.reason?.let { put("reason", AttributeValue.fromS(it)) }
        }
        dynamoDbAsyncClient.putItem(PutItemRequest.builder().tableName(tableName).item(item).build()).await()
    }

    override suspend fun deleteOverride(accountUid: UUID) {
        dynamoDbAsyncClient.deleteItem(
            DeleteItemRequest.builder().tableName(tableName).key(keyOf(accountScope(accountUid))).build()
        ).await()
    }

    private suspend fun batchGet(scopes: List<String>): List<Map<String, AttributeValue>> {
        val request = BatchGetItemRequest.builder()
            .requestItems(mapOf(tableName to KeysAndAttributes.builder().keys(scopes.map { keyOf(it) }).build()))
            .build()
        val response = dynamoDbAsyncClient.batchGetItem(request).await()
        val items = response.responses()[tableName].orEmpty()
        val unprocessed = response.unprocessedKeys()
        if (unprocessed.isNullOrEmpty()) return items

        log.warn("Retrying {} unprocessed account limits keys", unprocessed[tableName]?.keys()?.size)
        val retry = dynamoDbAsyncClient.batchGetItem(BatchGetItemRequest.builder().requestItems(unprocessed).build()).await()
        return items + retry.responses()[tableName].orEmpty()
    }

    private fun keyOf(scope: String) = mapOf("scope" to AttributeValue.fromS(scope))

    private fun Map<String, AttributeValue>.toLimitLayer(): LimitLayer =
        this["limits"]?.m().orEmpty().mapNotNull { (key, value) ->
            val limit = AccountLimit.fromKey(key) ?: return@mapNotNull null
            val number = value.n()?.toIntOrNull() ?: return@mapNotNull null
            limit to number
        }.toMap()
}
