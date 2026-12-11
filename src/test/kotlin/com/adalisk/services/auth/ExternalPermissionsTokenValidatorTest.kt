package com.adalisk.services.auth

import com.adalisk.services.controller.internal.HEALTH_CHECK_PATH
import com.adalisk.services.service.UserService
import io.micronaut.http.HttpRequest
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.reactive.asFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verifyBlocking
import org.mockito.kotlin.verifyNoInteractions

class ExternalPermissionsTokenValidatorTest {

    private val userService = mock<UserService>()
    private val validator = ExternalPermissionsTokenValidator(userService, mock<JwtParser>(), "api-token")

    @Test
    fun doesNotResolvePermissionsForTheHealthCheck() = runTest {
        val authentications = validator.validateToken("pt-probe", HttpRequest.GET<Any>(HEALTH_CHECK_PATH)).asFlow().toList()

        assertTrue(authentications.isEmpty())
        verifyNoInteractions(userService)
    }

    @Test
    fun resolvesPermissionsForAnyOtherPath() = runTest {
        validator.validateToken("pt-probe", HttpRequest.GET<Any>("$HEALTH_CHECK_PATH/other")).asFlow().toList()

        verifyBlocking(userService) { getUserEffectivePermissions(publicToken = "pt-probe") }
    }
}
