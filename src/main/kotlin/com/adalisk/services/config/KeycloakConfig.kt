package com.adalisk.services.config

import io.micronaut.context.annotation.Bean
import io.micronaut.context.annotation.Factory
import io.micronaut.context.annotation.Property
import io.micronaut.context.annotation.Requires
import jakarta.inject.Singleton
import org.keycloak.OAuth2Constants
import org.keycloak.admin.client.Keycloak
import org.keycloak.admin.client.KeycloakBuilder

@Factory
class KeycloakConfig {

    @Bean(preDestroy = "close")
    @Singleton
    @Requires(property = "keycloak.base-url", pattern = ".+")
    @Requires(property = "keycloak.client-secret", pattern = ".+")
    fun keycloakAdmin(
        @Property(name = "keycloak.base-url") baseUrl: String,
        @Property(name = "keycloak.realm", defaultValue = "main") realm: String,
        @Property(name = "keycloak.client-id", defaultValue = "si-backend") clientId: String,
        @Property(name = "keycloak.client-secret") clientSecret: String,
    ): Keycloak = KeycloakBuilder.builder()
        .serverUrl(baseUrl.trimEnd('/'))
        .realm(realm)
        .grantType(OAuth2Constants.CLIENT_CREDENTIALS)
        .clientId(clientId)
        .clientSecret(clientSecret)
        .build()
}
