package com.adalisk.services.client

import com.adalisk.services.dto.BillingProfileResponse
import io.micronaut.http.HttpHeaders
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.PathVariable
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.annotation.Client
import io.micronaut.retry.annotation.Retryable
import java.util.UUID

@Client(id = "base-api")
@Retryable(attempts = "3", delay = "100ms")
interface CloudApiClient {
    @Post("/v1/billing/profile/{accountUid}")
    @Produces(MediaType.APPLICATION_JSON)
    @Header(name = HttpHeaders.CONTENT_TYPE, value = MediaType.APPLICATION_JSON)
    suspend fun createProfile(
        @PathVariable accountUid: UUID,
        @Header(HttpHeaders.AUTHORIZATION) bearer: String,
    ): BillingProfileResponse
}
