package io.maestra.mobile_sdk.managers

import android.content.Context
import io.maestra.mobile_sdk.InitializeLock
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.logger.maestraLogW
import io.maestra.mobile_sdk.models.*
import io.maestra.mobile_sdk.models.operation.OperationResponseBaseInternal
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.loggingRunCatching
import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

internal object MaestraEventManager {

    private const val EMPTY_JSON_OBJECT = "{}"
    private const val NULL_JSON = "null"

    const val IN_APP_OPERATION_VIEW_TYPE = "Inapp.Show"
    const val IN_APP_OPERATION_CLICK_TYPE = "Inapp.Click"
    const val IN_APP_OPERATION_TARGETING_TYPE = "Inapp.Targeting"
    const val IN_APP_OPERATION_SHOW_FAILURE_TYPE = "Inapp.ShowFailure"

    private val gson = Gson()

    val eventFlow = MutableSharedFlow<InAppEventType>(replay = 20)

    private val poolDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val timeProvider by maestraInject { timeProvider }

    fun appInstalled(
        context: Context,
        initData: InitData,
        shouldCreateCustomer: Boolean,
    ): Unit = loggingRunCatching {
        val eventType = if (shouldCreateCustomer) {
            EventType.AppInstalled
        } else {
            EventType.AppInstalledWithoutCustomer
        }
        asyncOperation(context, Event(eventType = eventType, body = gson.toJson(initData)))
        updateLastInfoUpdateTime()
    }

    fun appInfoUpdate(
        context: Context,
        initData: UpdateData,
    ): Unit = loggingRunCatching {
        asyncOperation(
            context,
            Event(eventType = EventType.AppInfoUpdated, body = gson.toJson(initData)),
        )
        updateLastInfoUpdateTime()
    }

    fun appKeepalive(
        context: Context,
        initData: UpdateData,
    ): Unit = loggingRunCatching {
        asyncOperation(
            context,
            Event(eventType = EventType.AppKeepalive, body = gson.toJson(initData)),
        )
        updateLastInfoUpdateTime()
    }

    fun inAppShown(context: Context, body: String) {
        asyncOperation(context, IN_APP_OPERATION_VIEW_TYPE, body)
    }

    fun inAppClicked(context: Context, body: String) {
        asyncOperation(context, IN_APP_OPERATION_CLICK_TYPE, body)
    }

    fun sendUserTargeted(context: Context, body: String) {
        asyncOperation(context, IN_APP_OPERATION_TARGETING_TYPE, body)
    }

    fun inAppShowFailure(context: Context, body: String) {
        asyncOperation(context, IN_APP_OPERATION_SHOW_FAILURE_TYPE, body)
    }

    fun pushClicked(
        context: Context,
        clickData: TrackClickData,
    ): Unit = loggingRunCatching {
        asyncOperation(
            context,
            Event(eventType = EventType.PushClicked, body = gson.toJson(clickData)),
        )
    }

    fun appStarted(
        context: Context,
        trackVisitData: TrackVisitData,
    ): Unit = loggingRunCatching {
        asyncOperation(
            context,
            Event(eventType = EventType.TrackVisit, body = gson.toJson(trackVisitData)),
        )
    }

    fun asyncOperation(context: Context, name: String, body: String): Unit =
        asyncOperation(
            context,
            Event(
                eventType = EventType.AsyncOperation(name),
                body = if (body.isNotBlank() && body != NULL_JSON) body else EMPTY_JSON_OBJECT,
            ),
        )

    fun appStarted(): InAppEventType.AppStartup {
        return InAppEventType.AppStartup
    }

    private fun asyncOperation(
        context: Context,
        event: Event,
    ): Unit = loggingRunCatching {
        Maestra.maestraScope.launch(poolDispatcher) {
            InitializeLock.await(InitializeLock.State.SAVE_MAESTRA_CONFIG)
            DbManager.addEventToQueue(context, event)

            eventFlow.emit(InAppEventType.OrdinalEvent(event.eventType, event.body))
            loggingRunCatching {
                val configuration = DbManager.getConfigurations()
                val deviceUuid = MaestraPreferences.deviceUuid
                val isInstallEvent = event.eventType is EventType.AppInstalled ||
                    event.eventType is EventType.AppInstalledWithoutCustomer
                val isInitialized = !MaestraPreferences.isFirstInitialize || isInstallEvent
                if (!isInitialized || configuration == null) {
                    this@MaestraEventManager.maestraLogW(
                        "Event ${event.eventType.operation} will be sent later, " +
                            "because configuration was not initialized"
                    )
                    this@MaestraEventManager.maestraLogI(
                        "isFirstInitialize: ${MaestraPreferences.isFirstInitialize}, " +
                            "isInstallEvent: $isInstallEvent, configuration is null: ${configuration == null}"
                    )
                } else {
                    WorkerDelegate().sendEvent(
                        context = context,
                        configuration = configuration,
                        deviceUuid = deviceUuid,
                        event = event,
                        parent = this@MaestraEventManager,
                        shouldStartWorker = true,
                        shouldCountOffset = false
                    )
                    if (isInstallEvent) MaestraPreferences.isFirstInitialize = false
                }
            }
        }
    }

    fun <T, V : OperationResponseBaseInternal> syncOperation(
        name: String,
        body: T,
        classOfV: Class<V>,
        onSuccess: (V) -> Unit,
        onError: (MaestraError) -> Unit,
    ): Unit = loggingRunCatching {
        val configuration = checkConfiguration(onError) ?: return@loggingRunCatching

        val json = gson.toJson(body)
        MaestraLoggerImpl.d(this, "syncOperation. json: $json")
        val jsonBody = if (json.isNotBlank() && json != NULL_JSON) json else EMPTY_JSON_OBJECT
        val event = createSyncEvent(name, jsonBody)
        val deviceUuid = MaestraPreferences.deviceUuid
        MaestraDI.appModule.gatewayManager.sendEvent(
            configuration = configuration,
            deviceUuid = deviceUuid,
            event = event,
            classOfT = classOfV,
            shouldCountOffset = false,
            onSuccess = onSuccess,
            onError = onError,
        )
    }

    fun syncOperation(
        name: String,
        bodyJson: String,
        onSuccess: (String) -> Unit,
        onError: (MaestraError) -> Unit,
    ): Unit = loggingRunCatching {
        val configuration = checkConfiguration(onError) ?: return@loggingRunCatching

        val event = createSyncEvent(name, bodyJson)
        val deviceUuid = MaestraPreferences.deviceUuid

        MaestraDI.appModule.gatewayManager.sendEvent(
            configuration = configuration,
            deviceUuid = deviceUuid,
            event = event,
            shouldCountOffset = false,
            onSuccess = onSuccess,
            onError = onError,
        )
    }

    private fun createSyncEvent(
        name: String,
        bodyJson: String,
    ): Event {
        val eventType = EventType.SyncOperation(name)
        Maestra.maestraScope.launch {
            eventFlow.emit(InAppEventType.OrdinalEvent(eventType, bodyJson))
        }
        return Event(eventType = eventType, body = bodyJson)
    }

    private fun checkConfiguration(onError: (MaestraError) -> Unit): Configuration? {
        val configuration = DbManager.getConfigurations()
        if (MaestraPreferences.isFirstInitialize || configuration == null) {
            MaestraLoggerImpl.e(this, "Configuration was not initialized")
            onError.invoke(MaestraError.Unknown())
            return null
        }
        return configuration
    }

    fun sendEventsIfExist(context: Context): Unit = loggingRunCatching {
        if (DbManager.getFilteredEventsForBackgroundSend().isNotEmpty()) {
            BackgroundWorkManager.startOneTimeService(context)
        }
    }

    fun <T> operationBodyJson(body: T): String = gson.toJson(body)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun resetEventFlowCache() {
        eventFlow.resetReplayCache()
    }

    private fun updateLastInfoUpdateTime() {
        MaestraPreferences.lastInfoUpdateTime = timeProvider.currentTimeMillis()
    }
}
