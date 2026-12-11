package com.adalisk.services.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.slf4j.MDCContext
import kotlinx.coroutines.withContext
import org.slf4j.MDC
import java.util.concurrent.Executors

val virtualThreadDispatcher =
    Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

suspend inline fun <T> withIoAndMdc(noinline block: suspend CoroutineScope.() -> T): T =
    withContext(Dispatchers.IO + MDCContext(), block)

suspend inline fun <R> withVtAndMdc(crossinline block: suspend () -> R): R {
    val mdcSnapshot = MDC.getCopyOfContextMap()
    val mdcContext = if (mdcSnapshot != null) {
        MDCContext(mdcSnapshot)
    } else {
        MDCContext()
    }

    return withContext(virtualThreadDispatcher + mdcContext) {
        block()
    }
}