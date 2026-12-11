package com.adalisk.services.controller.internal

import com.adalisk.services.cache.CacheClient
import com.adalisk.services.dto.ServiceStatusDto
import com.adalisk.services.repository.AccountRepository
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType.APPLICATION_JSON
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.Status
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule.IS_ANONYMOUS
import io.swagger.v3.oas.annotations.Hidden
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

const val HEALTH_CHECK_PATH = "/v1/users/health"

@Controller
@Secured(IS_ANONYMOUS)
@Hidden
open class HealthCheckController(
    private val accountRepository: AccountRepository,
    private val cacheClient: CacheClient,
) {

    private val logger = LoggerFactory.getLogger(this::class.java)

    @Produces(APPLICATION_JSON)
    @Get("/status")
    @Status(HttpStatus.OK)
    open suspend fun getServiceStatus(): ServiceStatusDto =
        ServiceStatusDto()

    @Produces(APPLICATION_JSON)
    @Get(HEALTH_CHECK_PATH)
    open suspend fun getHealth(): HttpResponse<ServiceStatusDto> =
        try {
            accountRepository.ping()
            cacheClient.ping()
            HttpResponse.ok(ServiceStatusDto())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error("Health check failed", e)
            HttpResponse.status<ServiceStatusDto>(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ServiceStatusDto(status = "DOWN", message = "Database or cache is unavailable"))
        }
}
