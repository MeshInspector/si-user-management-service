package com.adalisk.services.service

import com.adalisk.services.dto.AccountBillingSnapshotMessage
import com.adalisk.services.exceptions.AccountNotFoundException
import com.fasterxml.jackson.databind.ObjectMapper
import io.micronaut.context.annotation.Requires
import io.micronaut.context.annotation.Value
import io.micronaut.context.event.ApplicationEventListener
import io.micronaut.discovery.event.ServiceReadyEvent
import io.micronaut.runtime.event.annotation.EventListener
import io.micronaut.runtime.event.ApplicationShutdownEvent
import jakarta.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import software.amazon.awssdk.services.sqs.SqsAsyncClient
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest
import software.amazon.awssdk.services.sqs.model.Message
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest
import kotlin.time.Duration.Companion.milliseconds

@Singleton
@Requires(property = "aws.sqs.billing-profile-updates-queue-url", notEquals = "")
class SqsBillingProfileConsumer(
    private val sqsAsyncClient: SqsAsyncClient,
    private val accountBillingStateService: AccountBillingStateService,
    private val objectMapper: ObjectMapper,
    @Value("\${aws.sqs.billing-profile-updates-queue-url}") private val queueUrl: String,
) : ApplicationEventListener<ServiceReadyEvent> {

    private val scope = CoroutineScope(Job())

    override fun onApplicationEvent(event: ServiceReadyEvent) {
        log.info("Starting SQS billing profile consumer for queue: {}", queueUrl)
        scope.launch { pollLoop() }
    }

    @EventListener
    fun onShutdown(@Suppress("UNUSED_PARAMETER") event: ApplicationShutdownEvent) {
        log.info("Stopping SQS billing profile consumer")
        scope.cancel()
    }

    private suspend fun pollLoop() {
        while (scope.isActive) {
            try {
                val request = ReceiveMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .maxNumberOfMessages(MAX_MESSAGES_PER_BATCH)
                    .waitTimeSeconds(LONG_POLL_WAIT_SECONDS)
                    .build()

                val messages = sqsAsyncClient.receiveMessage(request).await().messages()
                if (messages.isEmpty()) continue

                messages.forEach { handleMessage(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("SQS billing profile consumer poll failed", e)
                delay(POLL_BACKOFF_MILLIS.milliseconds)
            }
        }
    }

    private suspend fun handleMessage(message: Message) {
        try {
            val payload = objectMapper.readValue(message.body(), AccountBillingSnapshotMessage::class.java)
            accountBillingStateService.applySnapshot(payload)
            deleteMessage(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AccountNotFoundException) {
            log.warn("Billing snapshot not applied yet, message will be retried: {}", e.message)
        } catch (e: Exception) {
            log.error("SQS billing profile message handling failed, messageId={}", message.messageId(), e)
        }
    }

    private suspend fun deleteMessage(message: Message) {
        val request = DeleteMessageRequest.builder()
            .queueUrl(queueUrl)
            .receiptHandle(message.receiptHandle())
            .build()
        sqsAsyncClient.deleteMessage(request).await()
    }

    private companion object {
        private val log = LoggerFactory.getLogger(SqsBillingProfileConsumer::class.java)
        private const val MAX_MESSAGES_PER_BATCH = 10
        private const val LONG_POLL_WAIT_SECONDS = 20
        private const val POLL_BACKOFF_MILLIS = 5_000L
    }
}
