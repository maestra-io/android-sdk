package io.maestra.mobile_sdk.inapp.presentation

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.inapp.domain.models.InApp
import io.maestra.mobile_sdk.logger.maestraLogD
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.pollIf
import io.maestra.mobile_sdk.utils.TimeProvider
import io.maestra.mobile_sdk.utils.launchWithLock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.atomic.AtomicLong

internal class InAppMessageDelayedManager(private val timeProvider: TimeProvider, dispatcher: CoroutineDispatcher) {

    companion object {
        private const val DEFAULT_INITIAL_CAPACITY = 2
    }

    private val sequenceNumber = AtomicLong(0)
    private val coroutineScope = CoroutineScope(dispatcher + SupervisorJob() + Maestra.coroutineExceptionHandler)
    private var nextProcessQueueJob: Job? = null
    private val processingMutex = Mutex()
    private val pendingInAppComparator = compareBy<PendingInApp> { it.showTimeMillis }
        .thenByDescending { it.inApp.isPriority }
        .thenBy { it.sequenceNumber }

    private val pendingInApps = PriorityBlockingQueue(
        DEFAULT_INITIAL_CAPACITY,
        pendingInAppComparator
    )

    private val _inAppToShowFlow = MutableSharedFlow<Pair<InApp, Milliseconds>>()
    val inAppToShowFlow = _inAppToShowFlow.asSharedFlow()

    private data class PendingInApp(
        val inApp: InApp,
        val showTimeMillis: Long,
        val sequenceNumber: Long,
        val preparedTimeMs: Milliseconds,
    )

    internal fun process(inApp: InApp, preparedTimeMs: Milliseconds) {
        coroutineScope.launchWithLock(processingMutex) {
            maestraLogD("Processing In-App: ${inApp.id}, Priority: ${inApp.isPriority}, Delay: ${inApp.delayTime}")
            val delay = inApp.delayTime?.interval ?: 0L
            val showTime = timeProvider.currentTimeMillis() + delay

            pendingInApps.put(
                PendingInApp(
                    inApp = inApp,
                    showTimeMillis = showTime,
                    sequenceNumber = sequenceNumber.getAndIncrement(),
                    preparedTimeMs = preparedTimeMs,
                )
            )
            processQueue()
        }
    }

    internal fun onAppResumed() {
        maestraLogI("App resumed, re-evaluating scheduled In-Apps.")
        processQueue()
    }

    private fun processQueue() {
        if (pendingInApps.isEmpty()) return
        coroutineScope.launchWithLock(processingMutex) {
            nextProcessQueueJob?.cancel()

            val now = timeProvider.currentTimeMillis()

            pendingInApps.pollIf { it.showTimeMillis <= now }?.let { showCandidate ->
                maestraLogI("Winner found: ${showCandidate.inApp.id}. Emitting to show.")
                _inAppToShowFlow.emit(showCandidate.inApp to showCandidate.preparedTimeMs)

                do {
                    val inApp = pendingInApps.pollIf { it.showTimeMillis <= now }?.also { discarded ->
                        maestraLogI("Discarding other ready In-App: ${discarded.inApp.id}")
                    }
                } while (inApp != null)
            }
            scheduleNextProcess()
        }
    }

    private fun scheduleNextProcess() {
        pendingInApps.peek()?.let { nextInApp ->
            val now = timeProvider.currentTimeMillis()
            val delay = (nextInApp.showTimeMillis - now).coerceAtLeast(0)
            maestraLogI("Scheduling next In-App ${nextInApp.inApp.id} with delay: $delay ms.")
            nextProcessQueueJob = coroutineScope.launch {
                delay(delay)
                processQueue()
            }
        }
    }

    internal fun clearSession() {
        coroutineScope.launchWithLock(processingMutex) {
            nextProcessQueueJob?.cancel()
            pendingInApps.clear()
        }
    }
}
