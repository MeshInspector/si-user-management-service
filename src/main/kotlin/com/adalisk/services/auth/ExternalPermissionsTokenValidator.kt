package com.adalisk.services.auth

import com.adalisk.services.controller.internal.HEALTH_CHECK_PATH
import com.adalisk.services.service.UserService
import io.micronaut.context.annotation.Value
import io.micronaut.core.annotation.NonNull
import io.micronaut.core.annotation.Nullable
import io.micronaut.core.order.Ordered
import io.micronaut.http.HttpRequest
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.token.validator.TokenValidator
import jakarta.inject.Singleton
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.reactive.asPublisher
import org.reactivestreams.Publisher
import org.slf4j.LoggerFactory
import java.util.UUID

const val USER_UID_ATTR = "userUid"
const val USER_EMAIL_ATTR = "userEmail"
const val USER_DISABLED_ATTR = "disabled"
const val ACCOUNT_UID_ATTR = "accountUid"
const val ACCOUNT_NAME_ATTR = "accountName"
const val IS_PUBLIC_ACCESS = "isPublicAccess"
const val PUBLIC_TOKEN_ATTR = "publicToken"
const val REGION_RESTRICTED_ACCESS_ATTR = "regionRestrictedAccess"

@Singleton
class ExternalPermissionsTokenValidator(
    private val userService: UserService,
    private val jwtParser: JwtParser,
    @Value("\${user-management.api-token}") private val apiToken: String,
) : TokenValidator<HttpRequest<*>>, Ordered {

  private val log = LoggerFactory.getLogger(javaClass)

  override fun getOrder(): Int = Ordered.HIGHEST_PRECEDENCE

  override fun validateToken(
      token: @NonNull String,
      request: @Nullable HttpRequest<*>,
  ): @NonNull Publisher<Authentication> =
      flow {
            if (request?.path == HEALTH_CHECK_PATH) return@flow // Do not load UMS on status page
            if (token == apiToken) return@flow
            runCatching { retrievePermissions(token) }
                .onSuccess { emit(buildAuth(it)) }
                .onFailure {
                  log.warn("ExternalPermissionsTokenValidator => External auth failed: $token", it)
                }
      }
      .asPublisher()

  private suspend fun retrievePermissions(token: String): TokenAuthorizationResult {
    return if (token.startsWith("pt-")) {
        userService.getUserEffectivePermissions(publicToken = token)
            .toTokenAuthorizationResult(isPublicAccess = true, publicToken = token)
    } else {
        userService.getUserEffectivePermissions(
            userUid = UUID.fromString(jwtParser.extractUserUid(token))
        ).toTokenAuthorizationResult(isPublicAccess = false)
    }
  }
  private fun buildAuth(authorizationResult: TokenAuthorizationResult): Authentication =
      Authentication.build(
          authorizationResult.username,
          authorizationResult.permissions,
          mapOf(
              USER_UID_ATTR to authorizationResult.userUid,
              USER_EMAIL_ATTR to authorizationResult.userEmail,
              USER_DISABLED_ATTR to authorizationResult.disabled,
              ACCOUNT_UID_ATTR to authorizationResult.accountUid,
              ACCOUNT_NAME_ATTR to authorizationResult.accountName,
              IS_PUBLIC_ACCESS to authorizationResult.isPublicAccess,
              PUBLIC_TOKEN_ATTR to authorizationResult.publicToken,
              REGION_RESTRICTED_ACCESS_ATTR to authorizationResult.regionRestrictedAccess,
          ),
      )
}
