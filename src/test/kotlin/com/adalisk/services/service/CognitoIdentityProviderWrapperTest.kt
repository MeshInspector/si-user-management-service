package com.adalisk.services.service

import com.adalisk.services.dto.UserDto
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.kotlin.any
import org.mockito.kotlin.argThat
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType
import java.util.UUID

class CognitoIdentityProviderWrapperTest {

    private lateinit var cognitoClient: CognitoIdentityProviderClient
    private lateinit var cognitoWrapper: CognitoIdentityProviderWrapper
    private val userPoolId = "test-user-pool-id"

    @BeforeEach
    fun setup() {
        cognitoClient = Mockito.mock(CognitoIdentityProviderClient::class.java)
        cognitoWrapper = CognitoIdentityProviderWrapper(userPoolId, cognitoClient)
    }

    @Test
    fun testDisableUser() = runTest {
        val userName = UUID.randomUUID().toString()

        cognitoWrapper.disableUser(userName)

        verify(cognitoClient).adminDisableUser(
            argThat<AdminDisableUserRequest> {
                userPoolId() == userPoolId && username() == userName
            }
        )
    }

    @Test
    fun testEnableUser() = runTest {
        val userUid = UUID.randomUUID()

        cognitoWrapper.enableUser(userUid.toString())

        verify(cognitoClient).adminEnableUser(
            argThat<AdminEnableUserRequest> {
                userPoolId() == userPoolId && username() == userUid.toString()
            }
        )
    }

    @Test
    fun testIterateOverAllUsers() = runTest {
        val user1 = createUserType("user1@example.com", "User", "One")
        val user2 = createUserType("user2@example.com", "User", "Two")

        val response1 = ListUsersResponse.builder()
            .users(listOf(user1, user2))
            .paginationToken("nextToken")
            .build()

        val response2 = ListUsersResponse.builder()
            .users(emptyList<UserType>())
            .paginationToken("")
            .build()

        whenever(cognitoClient.listUsers(any<ListUsersRequest>()))
            .thenReturn(response1)
            .thenReturn(response2)

        val processedUsers = mutableListOf<UserDto>()
        val count = cognitoWrapper.iterateOverAllUsers { users ->
            processedUsers.addAll(users)
        }
        verify(cognitoClient, times(2)).listUsers(any<ListUsersRequest>())

        assertEquals(2, count)
        assertEquals(2, processedUsers.size)
        assertEquals("user1@example.com", processedUsers[0].email)
        assertEquals("user2@example.com", processedUsers[1].email)
    }

    @Test
    fun testToUserDtoWithValidAttributes() {
        val userType = createUserType("test@example.com", "John", "Doe")

        val userDto = userType.toUserDto()

        assertNotNull(userDto)
        assertEquals("test@example.com", userDto?.email)
        assertEquals("John", userDto?.firstName)
        assertEquals("Doe", userDto?.lastName)
        assertEquals(false, userDto?.disabled)
    }

    @Test
    fun testToUserDtoWithMissingAttributes() {
        val userType = UserType.builder()
            .attributes(
                AttributeType.builder().name("email").value("test@example.com").build()
                // Missing "sub" attribute
            )
            .enabled(true)
            .build()

        val userDto = userType.toUserDto()

        assertNull(userDto)
    }

    @Test
    fun testToUserDtoWithDisabledUser() {
        val userType = createUserType("test@example.com", "John", "Doe", false)

        val userDto = userType.toUserDto()

        assertNotNull(userDto)
        assertEquals(true, userDto?.disabled)
    }

    private fun createUserType(
        email: String,
        firstName: String,
        lastName: String,
        enabled: Boolean = true
    ): UserType {
        val uuid = UUID.randomUUID()
        return UserType.builder()
            .attributes(
                AttributeType.builder().name("sub").value(uuid.toString()).build(),
                AttributeType.builder().name("email").value(email).build(),
                AttributeType.builder().name("given_name").value(firstName).build(),
                AttributeType.builder().name("family_name").value(lastName).build()
            )
            .username(email)
            .enabled(enabled)
            .build()
    }
}
