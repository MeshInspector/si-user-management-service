package com.adalisk.services.controller

import com.adalisk.services.config.PostgresTestContainer
import com.adalisk.services.dto.ErrorResponseDto
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MutableHttpRequest
import io.micronaut.http.client.HttpClient
import io.micronaut.http.client.annotation.Client
import io.micronaut.http.client.exceptions.HttpClientResponseException
import io.micronaut.test.extensions.junit5.annotation.MicronautTest
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.assertThrows
import org.testcontainers.junit.jupiter.Testcontainers

@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@MicronautTest(transactional = false, environments = ["test"])
class GlobalExceptionHandlerTest {

    companion object {
        private val postgresContainer = PostgresTestContainer()

        init {
            postgresContainer.start()
        }
    }

    @Inject
    @field:Client("/")
    lateinit var client: HttpClient

    private fun notFound(request: MutableHttpRequest<Any>): HttpClientResponseException =
        assertThrows<HttpClientResponseException> { client.toBlocking().exchange(request, ErrorResponseDto::class.java) }

    @Test
    fun `missing docs resource is 404 with the method and path in the body`() {
        val exception = notFound(HttpRequest.GET("/ums-docs/public/res/swagger-ui-bundle.js.map"))

        assertEquals(HttpStatus.NOT_FOUND, exception.status)
        val body = exception.response.getBody(ErrorResponseDto::class.java).orElseThrow()
        assertEquals("No route for GET /ums-docs/public/res/swagger-ui-bundle.js.map", body.message)
        assertEquals("/ums-docs/public/res/swagger-ui-bundle.js.map", body.path)
    }
}
