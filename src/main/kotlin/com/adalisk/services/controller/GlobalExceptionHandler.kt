package com.adalisk.services.controller

import com.adalisk.services.dto.ErrorResponseDto
import com.adalisk.services.dto.LimitExceededResponseDto
import com.adalisk.services.exceptions.LimitExceededException
import com.adalisk.services.exceptions.ObjectNotFoundException
import io.micronaut.core.convert.exceptions.ConversionErrorException
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Error
import io.micronaut.http.server.exceptions.NotFoundException
import io.micronaut.security.authentication.AuthorizationException
import io.micronaut.web.router.exceptions.UnsatisfiedRouteException
import jakarta.validation.ConstraintViolationException
import org.slf4j.LoggerFactory

@Controller
open class GlobalExceptionHandler {
    private val log = LoggerFactory.getLogger(this::class.java)

    @Error(exception = IllegalAccessException::class, global = true)
    fun handleIllegalAccess(
        request: HttpRequest<*>,
        exception: IllegalAccessException
    ): HttpResponse<ErrorResponseDto> {
        log.warn("Illegal access: ${exception.message}")
        return HttpResponse.status<ErrorResponseDto>(HttpStatus.FORBIDDEN).body(
            ErrorResponseDto(
                status = HttpStatus.FORBIDDEN.code,
                error = HttpStatus.FORBIDDEN.reason,
                message = exception.message ?: "You do not have permission to perform this action",
                path = request.path,
            )
        )
    }

    @Error(exception = IllegalArgumentException::class, global = true)
    fun handleIllegalArgumentException(
        request: HttpRequest<*>,
        exception: IllegalArgumentException
    ): HttpResponse<ErrorResponseDto> {
        log.error("Illegal argument: ${exception.message}")
        return HttpResponse.badRequest(
            ErrorResponseDto(
                status = HttpStatus.BAD_REQUEST.code,
                error = HttpStatus.BAD_REQUEST.reason,
                message = exception.message ?: "Invalid request parameters",
                path = request.path,
            )
        )
    }

    @Error(exception = ConversionErrorException::class, global = true)
    fun handleConstraintViolation(
        request: HttpRequest<*>,
        exception: ConversionErrorException
    ): HttpResponse<ErrorResponseDto> {
        log.warn("Error parsing the request: ${exception.message}")
        return HttpResponse.badRequest(
            ErrorResponseDto(
                status = HttpStatus.BAD_REQUEST.code,
                error = HttpStatus.BAD_REQUEST.reason,
                message = "Error parsing the request",
                path = request.path,
            )
        )
    }

    @Error(exception = UnsatisfiedRouteException::class, global = true)
    fun handleUnsatisfiedRoute(
        request: HttpRequest<*>,
        exception: UnsatisfiedRouteException
    ): HttpResponse<ErrorResponseDto> {
        log.warn("Unsatisfied route argument: ${exception.message}")
        return HttpResponse.badRequest(
            ErrorResponseDto(
                status = HttpStatus.BAD_REQUEST.code,
                error = HttpStatus.BAD_REQUEST.reason,
                message = "Missing or invalid value for parameter [${exception.argument.name}]",
                path = request.path,
            )
        )
    }

    @Error(exception = ConstraintViolationException::class, global = true)
    fun handleConstraintViolation(
        request: HttpRequest<*>,
        exception: ConstraintViolationException
    ): HttpResponse<ErrorResponseDto> {
        val messages = exception.constraintViolations.joinToString("; ") { violation ->
            val path = violation.propertyPath?.toString() ?: ""
            "$path ${violation.message}"
        }
        log.warn("Validation failed: $messages")
        return HttpResponse.badRequest(
            ErrorResponseDto(
                status = HttpStatus.BAD_REQUEST.code,
                error = HttpStatus.BAD_REQUEST.reason,
                message = messages.ifBlank { "Validation failed" },
                path = request.path,
            )
        )
    }

    @Error(exception = NotFoundException::class, global = true)
    fun handleRouteNotFound(request: HttpRequest<*>, exception: NotFoundException): HttpResponse<ErrorResponseDto> {
        log.warn("No route for ${request.method} ${request.path}")
        return HttpResponse.status<ErrorResponseDto>(HttpStatus.NOT_FOUND).body(
            ErrorResponseDto(
                status = HttpStatus.NOT_FOUND.code,
                error = HttpStatus.NOT_FOUND.reason,
                message = "No route for ${request.method} ${request.path}",
                path = request.path
            )
        )
    }

    @Error(exception = RuntimeException::class, global = true)
    fun handleException(
        request: HttpRequest<*>,
        exception: Exception
    ): HttpResponse<ErrorResponseDto> {
        log.error("Unexpected error on ${request.method} ${request.path}: ${exception.message}", exception)
        return HttpResponse.serverError(
            ErrorResponseDto(
                status = HttpStatus.INTERNAL_SERVER_ERROR.code,
                error = HttpStatus.INTERNAL_SERVER_ERROR.reason,
                message = "An unexpected error occurred",
                path = request.path
            )
        )
    }

    @Error(exception = AuthorizationException::class, global = true)
    fun handleAuthorizationException(request: HttpRequest<*>, exception: AuthorizationException): HttpResponse<ErrorResponseDto> {
        log.error("Authorization error: ${exception.message}", exception)
        return HttpResponse.status<ErrorResponseDto>(HttpStatus.UNAUTHORIZED).body(
            ErrorResponseDto(
                status = HttpStatus.UNAUTHORIZED.code,
                error = HttpStatus.UNAUTHORIZED.reason,
                message = exception.message ?: "Authorization error",
                path = request.path
            )
        )
    }

    @Error(exception = LimitExceededException::class, global = true)
    fun handleLimitExceededException(request: HttpRequest<*>, exception: LimitExceededException): HttpResponse<LimitExceededResponseDto> {
        log.warn("Limit exceeded: ${exception.message}, current: ${exception.current}")
        return HttpResponse.status<LimitExceededResponseDto>(HttpStatus.CONFLICT).body(
            LimitExceededResponseDto(
                status = HttpStatus.CONFLICT.code,
                error = HttpStatus.CONFLICT.reason,
                message = exception.message ?: "Limit exceeded",
                path = request.path,
                limit = exception.limit.key,
                max = exception.max,
                current = exception.current,
            )
        )
    }

    @Error(exception = ObjectNotFoundException::class, global = true)
    fun handleObjectNotFoundException(request: HttpRequest<*>, exception: ObjectNotFoundException): HttpResponse<ErrorResponseDto> {
        return HttpResponse.status<ErrorResponseDto>(HttpStatus.NOT_FOUND).body(
            ErrorResponseDto(
                status = HttpStatus.NOT_FOUND.code,
                error = HttpStatus.NOT_FOUND.reason,
                message = exception.message ?: "Object not found",
                path = request.path
            )
        )
    }
}
