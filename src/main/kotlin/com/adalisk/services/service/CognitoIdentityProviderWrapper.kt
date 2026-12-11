package com.adalisk.services.service

import com.adalisk.services.dto.UserDto
import com.adalisk.services.util.withIoAndMdc
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType
import java.util.UUID

private const val COGNITO_PAGE_SIZE = 60

@Singleton
open class CognitoIdentityProviderWrapper(
    @Value("\${cognito.user-pool-id}") private val userPoolId: String,
    private val cognitoClient: CognitoIdentityProviderClient,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    open suspend fun disableUser(username: String): Unit = withIoAndMdc {
        log.info("Going to disable user with username = $username")
        val disableRequest = AdminDisableUserRequest.builder()
            .userPoolId(userPoolId)
            .username(username)
            .build()

        cognitoClient.adminDisableUser(disableRequest)
    }

    open suspend fun deleteUser(username: String): Unit = withIoAndMdc {
        log.info("Going to delete user with username = $username")
        val deleteRequest = AdminDeleteUserRequest.builder()
            .userPoolId(userPoolId)
            .username(username)
            .build()

        cognitoClient.adminDeleteUser(deleteRequest)
        log.info("The user with username = $username has been deleted")
    }

    open suspend fun enableUser(username: String): Unit = withIoAndMdc {
        log.info("Going to enable user with username = $username")
        val enableRequest = AdminEnableUserRequest.builder()
            .userPoolId(userPoolId)
            .username(username)
            .build()

        cognitoClient.adminEnableUser(enableRequest)
    }

    open suspend fun iterateOverAllUsers(
        handleChunk: suspend (users: List<UserDto>) -> Unit
    ): Int = withIoAndMdc {
        var localToken: String? = null
        var handledUsersNumber = 0
        do {
            val request = ListUsersRequest.builder()
                .userPoolId(userPoolId)
                .limit(COGNITO_PAGE_SIZE)
                .paginationToken(localToken)
                .build()

            val response = cognitoClient.listUsers(request)
            localToken = response.paginationToken()
            val users = response.users()
            handleChunk(users.mapNotNull { it.toUserDto() })
            handledUsersNumber += users.size
        } while (!localToken.isNullOrBlank())
        return@withIoAndMdc handledUsersNumber
    }
    
    open suspend fun findUsersByEmail(email: String): List<UserDto> = withIoAndMdc { // In Dev Cognito we can have multiple users with same email
        log.info("Looking for user with email = $email")
        val request = ListUsersRequest.builder()
            .userPoolId(userPoolId)
            .filter("email = \"$email\"")
            .limit(1)
            .build()
            
        val response = cognitoClient.listUsers(request)
        val users = response.users()
        
        return@withIoAndMdc users.mapNotNull{ it.toUserDto() }
    }
}

fun UserType.toUserDto(): UserDto? {
    val attributes = this.attributes().associate { it.name() to it.value() }
    if (attributes["sub"].isNullOrBlank() || attributes["email"].isNullOrBlank()) {
        return null
    }

    return UserDto(
        uid = UUID.fromString(attributes["sub"]),
        email = attributes["email"]!!,
        firstName = attributes["given_name"] ?: "",
        lastName = attributes["family_name"] ?: "",
        disabled = this.enabled() == false,
        username = this.username()
    )
}