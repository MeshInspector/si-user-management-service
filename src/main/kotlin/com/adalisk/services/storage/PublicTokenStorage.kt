package com.adalisk.services.storage

import com.adalisk.services.dto.UserPermissionsDto
import com.adalisk.services.repository.AccountRepository
import com.adalisk.services.repository.PermissionRepository
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import java.util.UUID
import kotlinx.coroutines.future.await
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest

@Singleton
class PublicTokenStorage(
    private val dynamoDbAsyncClient: DynamoDbAsyncClient,
    private val accountRepository: AccountRepository,
    private val permissionRepository: PermissionRepository,
    @param:Value("\${dynamodb.public-tokens-table-name}") private val publicTokenTableName: String,
) {
  private val logger = LoggerFactory.getLogger(this::class.java)

  suspend fun getByToken(token: String): PublicTokenRecord? {
    val getRequest = GetItemRequest.builder()
        .tableName(publicTokenTableName)
        .key(mapOf("token" to AttributeValue.builder().s(token).build()))
        .build()

    val item = dynamoDbAsyncClient.getItem(getRequest).await().item()
    if (item == null || item.isEmpty()) {
      logger.debug("Public token not found in DynamoDB: token={}", token)
      return null
    }

    val record = item.toPublicTokenRecord(token)
    val accountName = record.accountUid?.let { accountRepository.findByUid(it)?.accountName }
    val permissions = permissionRepository.findByCodeInList(
            record.permissionsAllowed.mapNotNull { it.permissionCode }
    )
    val result = record.copy(
            accountName = accountName,
            permissionsAllowed =
                permissions.map {
                  UserPermissionsDto(permissionCode = it.code, permissionUid = it.uid)
                },
        )
    return result
  }
}

private fun Map<String, AttributeValue>.toPublicTokenRecord(token: String): PublicTokenRecord {
  val permissions = get("permissionsAllowed")?.s().splitByComma().map { UserPermissionsDto(permissionCode = it) }

  return PublicTokenRecord(
      token = token,
      accountUid = get("accountUid")?.s().toUUID(),
      createdByUid = get("createdByUid")?.s().toUUID(),
      permissionsAllowed = permissions,
      userUid = get("userUid")?.s().toUUID(),
      caseCode = get("caseCode")?.s(),
      filePaths = get("filePaths")?.s().splitByComma(),
      configUid = get("configUid")?.s(),
      disabled = get("disabled")?.bool() ?: false,
  )
}

private fun String?.splitByComma(): List<String> =
    this?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

private fun String?.toUUID(): UUID? = this?.let { UUID.fromString(it) }

data class PublicTokenRecord(
    val token: String,
    val accountUid: UUID?,
    val accountName: String? = null,
    val createdByUid: UUID?,
    val permissionsAllowed: List<UserPermissionsDto>,
    val userUid: UUID? = null,
    val caseCode: String? = null,
    val filePaths: List<String> = emptyList(),
    val configUid: String? = null,
    val disabled: Boolean = false,
)
