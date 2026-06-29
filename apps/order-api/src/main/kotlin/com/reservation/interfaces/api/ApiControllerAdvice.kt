package com.reservation.interfaces.api

import com.reservation.support.error.CoreException
import com.reservation.support.error.ErrorType
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class ApiControllerAdvice {
    private val log = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(CoreException::class)
    fun handleCoreException(e: CoreException): ResponseEntity<ApiResponse<Unit>> {
        val type = e.errorType
        log.warn("CoreException: {} - {}", type.code, e.message)
        return ResponseEntity
            .status(type.status)
            .body(ApiResponse.fail(type.code, e.message ?: type.message))
    }

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ApiResponse<Unit>> {
        log.error("Unhandled exception", e)
        val type = ErrorType.INTERNAL_ERROR
        return ResponseEntity
            .status(type.status)
            .body(ApiResponse.fail(type.code, type.message))
    }
}
