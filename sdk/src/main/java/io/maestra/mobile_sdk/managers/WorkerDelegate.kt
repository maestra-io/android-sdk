package io.maestra.mobile_sdk.managers

import android.content.Context
import androidx.work.ListenableWorker
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.Configuration
import io.maestra.mobile_sdk.models.Event
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import kotlinx.coroutines.launch
import java.util.concurrent.CountDownLatch

internal class WorkerDelegate {

    private var isWorkerStopped = false

    fun sendEventsWithResult(
        context: Context,
        parent: Any,
    ): ListenableWorker.Result {
        maestraLogI("Start working...")

        try {
            Maestra.initComponents(context)

            val configuration = DbManager.getConfigurations()

            if (MaestraPreferences.isFirstInitialize || configuration == null) {
                MaestraLoggerImpl.e(parent, "Configuration was not initialized")
                return ListenableWorker.Result.failure()
            }

            val events = DbManager.getFilteredEventsForBackgroundSend()
            return if (events.isEmpty()) {
                maestraLogI("Events list is empty")
                if (DbManager.getFilteredEvents().isEmpty()) {
                    ListenableWorker.Result.success()
                } else {
                    maestraLogI("Database contains events that can't be sent right now. Worker will restart",)
                    ListenableWorker.Result.retry()
                }
            } else {
                MaestraLoggerImpl.d(parent, "Will be sent ${events.size}")

                sendEvents(context, events, configuration, parent)

                when {
                    isWorkerStopped -> ListenableWorker.Result.failure()
                    DbManager.getFilteredEvents().isNullOrEmpty() ->
                        ListenableWorker.Result.success()
                    else -> ListenableWorker.Result.retry()
                }
            }
        } catch (e: Exception) {
            MaestraLoggerImpl.e(parent, "Failed events work", e)
            return ListenableWorker.Result.failure()
        }
    }

    private fun sendEvents(
        context: Context,
        events: List<Event>,
        configuration: Configuration,
        parent: Any,
    ) = LoggingExceptionHandler.runCatching {
        val eventsCount = events.size - 1
        val deviceUuid = MaestraPreferences.deviceUuid

        events.forEachIndexed { index, event ->
            if (isWorkerStopped) return@runCatching
            sendEvent(
                context = context,
                configuration = configuration,
                deviceUuid = deviceUuid,
                event = event,
                parent = parent,
                index = index,
                eventsCount = eventsCount,
                shouldStartWorker = false,
                shouldCountOffset = true,
            )
        }
    }

    fun sendEvent(
        context: Context,
        configuration: Configuration,
        deviceUuid: String,
        event: Event,
        parent: Any,
        index: Int = 0,
        eventsCount: Int = 1,
        shouldStartWorker: Boolean = false,
        shouldCountOffset: Boolean = true,
    ) {
        val countDownLatch = CountDownLatch(1)

        MaestraDI.appModule.gatewayManager.sendAsyncEvent(
            configuration = configuration,
            deviceUuid = deviceUuid,
            event = event,
            shouldCountOffset = shouldCountOffset
        ) { isSent ->
            Maestra.maestraScope.launch {
                if (isSent) {
                    DbManager.removeEventFromQueue(event)
                } else if (shouldStartWorker) {
                    BackgroundWorkManager.startOneTimeService(context)
                }

                MaestraLoggerImpl.i(
                    parent,
                    "sent event index #$index id #${event.uid} from $eventsCount",
                )

                countDownLatch.countDown()
            }
        }

        try {
            countDownLatch.await()
        } catch (e: InterruptedException) {
            MaestraLoggerImpl.e(parent, "doWork -> sending was interrupted", e)
        }
    }

    fun onEndWork(parent: Any) {
        isWorkerStopped = true
        MaestraLoggerImpl.d(parent, "onStopped work")
    }
}
