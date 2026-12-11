package com.adalisk.services.statuspage

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.StatusPageOverrideRequestDto
import com.adalisk.services.entity.User
import com.adalisk.services.repository.UserRepository
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.UUID

class StatusPageOverrideServiceTest {

    private val storage = InMemoryStatusPageOverrideStorage()
    private val userRepository = mock<UserRepository>()
    private val userSecurityContext = mock<UserSecurityContext>()
    private val service = StatusPageOverrideService(storage, userRepository, userSecurityContext)
    private val uid = UUID.randomUUID()
    private val request = StatusPageOverrideRequestDto(StatusPageCheckStatus.OUT_OF_SERVICE)

    private fun user() = User(
        uid = uid,
        firstName = "Root",
        lastName = "Admin",
        email = "root@example.com",
        accountId = 1,
        disabled = false,
        systemUser = false,
        username = "root",
    )

    @Test
    fun recordsTheEmailOfTheRootAdmin() = runBlocking {
        whenever(userSecurityContext.getCurrentUserUid()).thenReturn(uid)
        whenever(userRepository.findByUid(uid)).thenReturn(user())

        assertEquals("root@example.com", service.put("cases-api", request).updatedBy)
    }

    @Test
    fun rejectsCallerWithoutUserUid() = runBlocking {
        whenever(userSecurityContext.getCurrentUserUid()).thenReturn(null)

        assertThrows<IllegalAccessException> { runBlocking { service.put("cases-api", request) } }
        assertTrue(storage.findAll().isEmpty())
    }

    @Test
    fun rejectsCallerWhoseUserDoesNotExist() = runBlocking {
        whenever(userSecurityContext.getCurrentUserUid()).thenReturn(uid)
        whenever(userRepository.findByUid(uid)).thenReturn(null)

        assertThrows<IllegalAccessException> { runBlocking { service.put("cases-api", request) } }
        assertTrue(storage.findAll().isEmpty())
    }
}
