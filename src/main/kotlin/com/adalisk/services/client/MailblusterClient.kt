package com.adalisk.services.client

import com.adalisk.services.dto.MailblusterLeadDto
import io.micronaut.http.HttpHeaders
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Header
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Produces
import io.micronaut.http.client.annotation.Client
import io.micronaut.retry.annotation.Retryable

@Client(id = "mailbluster")
@Retryable(attempts = "3", delay = "500ms")
interface MailblusterClient {
    @Post("/api/leads")
    @Produces(MediaType.APPLICATION_JSON)
    @Header(name = HttpHeaders.CONTENT_TYPE, value = MediaType.APPLICATION_JSON)
    suspend fun createLead(
        @Header(HttpHeaders.AUTHORIZATION) apiKey: String,
        @Body lead: MailblusterLeadDto,
    ): String
}
