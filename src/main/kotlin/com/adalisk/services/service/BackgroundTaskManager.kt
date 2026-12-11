package com.adalisk.services.service

import jakarta.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.slf4j.MDCContext

@Singleton
class BackgroundTaskManager : CoroutineScope {
    private val job = SupervisorJob()
    override val coroutineContext = MDCContext() + Dispatchers.IO + job

    fun runBackground(task: suspend () -> Unit) {
        launch {
            task()
        }
    }
}