package com.adalisk.services.config

import io.micronaut.context.annotation.Bean
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Value
import jakarta.inject.Singleton
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient

@Factory
class AwsClientFactory(
    @Value("\${aws.region}") private val awsRegion: String
) {
    @Bean(preDestroy = "close")
    @Singleton
    fun cognitoIdentityProviderClient(): CognitoIdentityProviderClient {
        return CognitoIdentityProviderClient.builder()
            .region(Region.of(awsRegion))
            .build()
    }
}