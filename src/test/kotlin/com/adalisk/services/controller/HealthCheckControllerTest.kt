package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.ServiceStatusDto
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.junit.jupiter.Testcontainers

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class HealthCheckControllerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    @Test
    fun testGetServiceStatus() {
        val serviceStatus = client.toBlocking().retrieve(
            HttpRequest.GET<ServiceStatusDto>("/status")
                .header("Accept", "application/json"),
            ServiceStatusDto::class.java
        )

        assertNotNull(serviceStatus)
        assertNotNull(serviceStatus.status)
        assertNotNull(serviceStatus.application)
        assertNotNull(serviceStatus.timestamp)
        assertNotNull(serviceStatus.message)

        assertEquals("UP", serviceStatus.status)
        assertEquals("user-management", serviceStatus.application)
        assertEquals("Service is running", serviceStatus.message)
    }

    @Test
    fun testGetHealth() {
        val response = client.toBlocking().exchange(
            HttpRequest.GET<ServiceStatusDto>("/v1/users/health")
                .header("Accept", "application/json"),
            ServiceStatusDto::class.java
        )

        assertEquals(HttpStatus.OK, response.status())
        assertEquals("UP", response.body()?.status)
    }
}
