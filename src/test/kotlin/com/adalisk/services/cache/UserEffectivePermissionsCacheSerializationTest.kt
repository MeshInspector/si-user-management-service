package com.adalisk.services.cache

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.UserEffectivePermissionsDto
import com.fasterxml.jackson.databind.ObjectMapper
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.junit.jupiter.Testcontainers
import java.util.UUID

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class UserEffectivePermissionsCacheSerializationTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    lateinit var jsonMapper: ObjectMapper

    @Test
    fun `permissions of a user with an empty username survive the cache round trip`() {
        val permissions = UserEffectivePermissionsDto(
            userUid = UUID.randomUUID(),
            userEmail = "legacy@example.com",
            firstName = "",
            lastName = "",
            disabled = false,
            username = "",
            accountUid = UUID.randomUUID(),
            accountName = "Legacy",
        )

        val restored = jsonMapper.readValue(jsonMapper.writeValueAsString(permissions), UserEffectivePermissionsDto::class.java)

        assertEquals(permissions, restored)
    }
}
