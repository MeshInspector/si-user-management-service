package com.adalisk.services.statuspage

import com.adalisk.services.auth.UserSecurityContext
import com.adalisk.services.dto.StatusPageOverrideDto
import com.adalisk.services.dto.StatusPageOverrideRequestDto
import com.adalisk.services.repository.UserRepository
import jakarta.inject.Singleton
import java.time.Instant

@Singleton
open class StatusPageOverrideService(
    private val storage: StatusPageOverrideStorage,
    private val userRepository: UserRepository,
    private val userSecurityContext: UserSecurityContext,
) {

    open suspend fun findAll(): List<StatusPageOverrideDto> = storage.findAll().sortedBy { it.checkId }.map { it.toDto() }

    open suspend fun put(checkId: String, request: StatusPageOverrideRequestDto): StatusPageOverrideDto {
        requireValidCheckId(checkId)
        val message = request.message?.trim()?.takeIf { it.isNotEmpty() }
        require((message?.length ?: 0) <= MAX_MESSAGE_LENGTH) { "Message must be at most $MAX_MESSAGE_LENGTH characters" }
        val override = StatusPageOverride(
            checkId = checkId,
            status = request.status,
            message = message,
            updatedBy = currentUserName(),
            updatedAt = Instant.now(),
        )
        storage.put(override)
        return override.toDto()
    }

    open suspend fun delete(checkId: String) {
        requireValidCheckId(checkId)
        storage.delete(checkId)
    }

    open suspend fun deleteAll() = storage.deleteAll()

    private fun requireValidCheckId(checkId: String) =
        require(CHECK_ID_PATTERN.matches(checkId)) { "Check id must match ${CHECK_ID_PATTERN.pattern}" }

    private suspend fun currentUserName(): String {
        val uid = userSecurityContext.getCurrentUserUid()
            ?: throw IllegalAccessException("Status overrides can only be changed by a user")
        val user = userRepository.findByUid(uid)
            ?: throw IllegalAccessException("User $uid not found")
        return user.email
    }

    private fun StatusPageOverride.toDto() = StatusPageOverrideDto(checkId, status, message, updatedBy, updatedAt)

    companion object {
        const val MAX_MESSAGE_LENGTH = 500
        private val CHECK_ID_PATTERN = Regex("^[a-z0-9-]{1,64}$")
    }
}
