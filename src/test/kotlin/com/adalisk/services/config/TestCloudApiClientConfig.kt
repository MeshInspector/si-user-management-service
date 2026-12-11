package com.adalisk.services.config

import com.adalisk.services.client.CloudApiClient
import com.adalisk.services.dto.BillingProfileResponse
import com.adalisk.services.entity.AccessStatus
import com.adalisk.services.entity.BillingPlanStatus
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Replaces
import jakarta.inject.Singleton
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.wheneverBlocking
import java.math.BigDecimal
import java.util.UUID

@Factory
class TestCloudApiClientConfig {

    val cloudApiClientMock: CloudApiClient = mock<CloudApiClient>().also { stubCreateProfile(it) }

    @Singleton
    @Replaces(CloudApiClient::class)
    fun mockCloudApiClient(): CloudApiClient = cloudApiClientMock
}

fun stubCreateProfile(cloudApiClient: CloudApiClient) {
    wheneverBlocking { cloudApiClient.createProfile(any(), any()) } doReturn BillingProfileResponse(
        accountUid = UUID.randomUUID(),
        chargebeeCustomerId = null,
        currentPlanCode = "PAY_AS_YOU_GO",
        currentPlanStatus = BillingPlanStatus.BETA,
        accessStatus = AccessStatus.ACTIVE,
        currentBalance = BigDecimal.ZERO,
        canPerformBillableOperations = false,
    )
}
