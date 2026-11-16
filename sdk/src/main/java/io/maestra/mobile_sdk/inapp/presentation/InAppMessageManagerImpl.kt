package io.maestra.mobile_sdk.inapp.presentation

import android.app.Activity
import io.maestra.mobile_sdk.InitializeLock
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.firstOverlayVariant
import io.maestra.mobile_sdk.gatedTags
import io.maestra.mobile_sdk.inapp.data.managers.SEND_INAPP_TAGS_FEATURE
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.InAppActionCallbacks
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.FeatureToggleManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.interactors.InAppInteractor
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.MobileConfigRepository
import io.maestra.mobile_sdk.inapp.domain.models.InApp
import io.maestra.mobile_sdk.inapp.domain.models.InAppType
import io.maestra.mobile_sdk.inapp.domain.models.OnInAppClick
import io.maestra.mobile_sdk.inapp.domain.models.OnInAppDismiss
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.ShowReservationOutcome
import io.maestra.mobile_sdk.inapp.domain.models.OnInAppNotShown
import io.maestra.mobile_sdk.inapp.domain.models.OnInAppShown
import io.maestra.mobile_sdk.inapp.presentation.view.BridgeErrorCode
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.managers.MaestraEventManager
import io.maestra.mobile_sdk.managers.UserVisitManager
import io.maestra.mobile_sdk.millisToTimeSpan
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.models.Timestamp
import io.maestra.mobile_sdk.monitoring.domain.interfaces.MonitoringInteractor
import io.maestra.mobile_sdk.utils.TimeProvider
import io.maestra.mobile_sdk.utils.loggingRunCatching
import io.maestra.mobile_sdk.utils.loggingRunCatchingSuspending
import com.android.volley.VolleyError
import com.google.gson.JsonElement
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach

internal class InAppMessageManagerImpl(
    private val inAppMessageViewDisplayer: InAppMessageViewDisplayer,
    private val inAppInteractor: InAppInteractor,
    private val defaultDispatcher: CoroutineDispatcher,
    private val monitoringInteractor: MonitoringInteractor,
    private val sessionStorageManager: SessionStorageManager,
    private val userVisitManager: UserVisitManager,
    private val inAppMessageDelayedManager: InAppMessageDelayedManager,
    private val timeProvider: TimeProvider,
    private val featureToggleManager: FeatureToggleManager,
) : InAppMessageManager {

    init {
        sessionStorageManager.addSessionExpirationListener {
            maestraLogI("Start a new session now!")
            handleSessionExpiration()
        }
    }

    private var processingJob: Job? = null

    private val inAppScope =
        CoroutineScope(defaultDispatcher + SupervisorJob() + Maestra.coroutineExceptionHandler)

    override fun listenEventAndInApp() {
        processingJob = inAppScope.launch {
            launch {
                inAppInteractor.listenToTargetingEvents()
            }
            launch {
                handleInAppFromInteractor()
            }
            launch {
                handleInAppFromDelayedManager()
            }
        }
    }

    private suspend fun handleInAppFromInteractor() {
        inAppInteractor.processEventAndConfig()
            .onEach { (inApp, preparedTimeMs) ->
                maestraLogI("Got in-app from interactor: ${inApp.id}. Processing with DelayedManager.")
                inAppMessageDelayedManager.process(inApp, preparedTimeMs)
            }
            .collect()
    }

    private suspend fun handleInAppFromDelayedManager() {
        inAppMessageDelayedManager.inAppToShowFlow.collect { (inApp, preparedTimeMs) ->
            maestraLogI("Got in-app from DelayedManager: ${inApp.id}")
            withContext(Dispatchers.Main) {
                if (inAppMessageViewDisplayer.isInAppActive()) {
                    maestraLogI("InApp is active. Skip ${inApp.id}")
                    return@withContext
                }

                val inAppMessage = inApp.firstOverlayVariant()
                if (inAppMessage == null) {
                    maestraLogI("InApp ${inApp.id} has no variant an overlay can show. Skipping.")
                    return@withContext
                }

                val hold = inAppInteractor.reserveOverlayShow(inApp)
                if (hold == ShowReservationOutcome.REFUSED) {
                    maestraLogI("InApp ${inApp.id} failed final show-limits and frequency check. Skipping.")
                    return@withContext
                }

                val tags = inApp.gatedTags(featureToggleManager.isEnabled(SEND_INAPP_TAGS_FEATURE))
                val callbacks = ShowCallbacks(inApp, inAppMessage, tags, preparedTimeMs, holdsBudget = hold == ShowReservationOutcome.GRANTED)

                inAppMessageViewDisplayer.tryShowInAppMessage(
                    inAppType = inAppMessage,
                    onRenderStart = callbacks.onRenderStart,
                    tags = tags,
                    inAppActionCallbacks = callbacks
                )
            }
        }
    }

    override fun showInAppById(
        inAppId: String,
        extraParams: Map<String, JsonElement>,
        requesterIsActive: () -> Boolean,
        onOutcome: OnShowInAppOutcome,
    ) {
        val tapTick = timeProvider.monotonicMillis()
        val outcome = TerminalOutcome(onOutcome)
        inAppScope.launch {
            runCatching { showRequestedInApp(inAppId, extraParams, requesterIsActive, tapTick, outcome) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    MaestraLoggerImpl.e(this@InAppMessageManagerImpl, "Showing in-app $inAppId on request failed", error)
                    outcome.settle(ShowInAppOutcome.NotShown(BridgeErrorCode.SHOW_FAILED))
                }
        }
    }

    private suspend fun showRequestedInApp(
        inAppId: String,
        extraParams: Map<String, JsonElement>,
        requesterIsActive: () -> Boolean,
        tapTick: Milliseconds,
        outcome: TerminalOutcome,
    ) {
        val inAppToShow = inAppInteractor.getInAppToShowById(inAppId) ?: run {
            maestraLogI("Nothing to show for in-app $inAppId")
            outcome.settle(ShowInAppOutcome.NotShown(BridgeErrorCode.UNKNOWN_INAPP))
            return
        }
        val (inApp, variant) = inAppToShow
        val tags = inApp.gatedTags(featureToggleManager.isEnabled(SEND_INAPP_TAGS_FEATURE))
        val callbacks = ShowCallbacks(
            inApp,
            variant,
            tags,
            preparedTime = timeProvider.monotonicElapsedSince(tapTick),
            outcome = outcome,
        )
        withContext(Dispatchers.Main) {
            if (!requesterIsActive()) {
                maestraLogI("The page that asked for in-app $inAppId is gone, showing nothing")
                outcome.settle(ShowInAppOutcome.NotShown(BridgeErrorCode.NOT_VISIBLE))
                return@withContext
            }
            inAppMessageViewDisplayer.showInAppMessageNow(
                inAppType = variant,
                onRenderStart = callbacks.onRenderStart,
                tags = tags,
                extraParams = extraParams,
                inAppActionCallbacks = callbacks
            )
        }
    }

    private inner class ShowCallbacks(
        inApp: InApp,
        private val variant: InAppType,
        tags: Map<String, String>?,
        preparedTime: Milliseconds,
        private val holdsBudget: Boolean = false,
        private val outcome: TerminalOutcome? = null,
    ) : InAppActionCallbacks {

        private var renderStartTime = Timestamp(0L)

        private val state = AtomicReference<ShowState>(ShowState.Pending)

        val onRenderStart: () -> Unit = { renderStartTime = timeProvider.currentTimestamp() }

        override val onInAppClick = OnInAppClick {
            inAppInteractor.sendInAppClicked(variant.inAppId, tags)
        }
        override val onInAppShown = OnInAppShown {
            val shown = ShowState.Shown(at = timeProvider.currentTimestamp())
            if (!state.compareAndSet(ShowState.Pending, shown)) return@OnInAppShown
            outcome?.settle(ShowInAppOutcome.Shown)
            handleInAppShown(shown.at, renderStartTime, preparedTime, variant, tags)
        }
        override val onInAppDismiss = OnInAppDismiss {
            when (val current = state.get()) {
                is ShowState.Shown -> inAppInteractor.saveInAppDismissTime(inApp, current.at)
                else -> settleAsNotShown()
            }
        }
        override val onInAppNotShown = OnInAppNotShown { settleAsNotShown() }

        private fun settleAsNotShown() {
            if (!state.compareAndSet(ShowState.Pending, ShowState.NotShown)) return
            if (holdsBudget) inAppInteractor.releaseOverlayShow(variant.inAppId)
            outcome?.settle(ShowInAppOutcome.NotShown(BridgeErrorCode.SHOW_FAILED))
        }
    }

    private sealed interface ShowState {
        data object Pending : ShowState

        data class Shown(val at: Timestamp) : ShowState

        data object NotShown : ShowState
    }

    private class TerminalOutcome(private val listener: OnShowInAppOutcome) {
        private val settled = AtomicBoolean(false)

        fun settle(outcome: ShowInAppOutcome) {
            if (!settled.compareAndSet(false, true)) return
            loggingRunCatching { listener.onOutcome(outcome) }
        }
    }

    override fun requestConfig(): Job {
        return inAppScope.launch(CoroutineExceptionHandler { _, error ->
            if (error is VolleyError) {
                when (error.networkResponse?.statusCode) {
                    MobileConfigRepository.CONFIG_NOT_FOUND -> MaestraLoggerImpl.w(InAppMessageManagerImpl, "Config not found", error)
                    else -> MaestraLoggerImpl.e(InAppMessageManagerImpl, "Failed to get config", error)
                }
            } else {
                MaestraLoggerImpl.e(
                    this@InAppMessageManagerImpl::class,
                    "Failed to get config",
                    error
                )
            }
        }) {
            inAppInteractor.fetchMobileConfig()
        }
    }

    override fun initLogs() {
        monitoringInteractor.processLogs()
    }

    override fun registerInAppCallback(inAppCallback: InAppCallback) = loggingRunCatching {
        inAppMessageViewDisplayer.registerInAppCallback(inAppCallback)
    }

    override fun unregisterInAppCallback(): Unit = loggingRunCatching {
        inAppMessageViewDisplayer.unregisterInAppCallback()
    }

    override fun registerCurrentActivity(activity: Activity): Unit = loggingRunCatching {
        inAppMessageViewDisplayer.registerCurrentActivity(activity)
    }

    override fun onPauseCurrentActivity(activity: Activity): Unit = loggingRunCatching {
        inAppMessageViewDisplayer.onPauseCurrentActivity(activity)
    }

    override fun onStopCurrentActivity(activity: Activity): Unit = loggingRunCatching {
        inAppMessageViewDisplayer.onStopCurrentActivity(activity)
    }

    override fun onResumeCurrentActivity(activity: Activity): Unit = loggingRunCatching {
        inAppMessageViewDisplayer.onResumeCurrentActivity(
            activity = activity,
            isNeedToShow = { !sessionStorageManager.isSessionExpiredOnLastCheck() },
            onAppResumed = { inAppMessageDelayedManager.onAppResumed() }
        )
    }

    override fun handleSessionExpiration() {
        inAppScope.launch {
            loggingRunCatchingSuspending {
                withContext(Dispatchers.Main) {
                    inAppMessageViewDisplayer.dismissCurrentInApp()
                }
            }
            processingJob?.cancel()
            maestraLogI("──────────────── [New session] ────────────────")
            inAppInteractor.beginNewSession()
            loggingRunCatching { userVisitManager.saveUserVisit() }
            loggingRunCatching { inAppMessageDelayedManager.clearSession() }
            loggingRunCatching { InitializeLock.reset(InitializeLock.State.APP_STARTED) }
            loggingRunCatching { listenEventAndInApp() }
            loggingRunCatching { initLogs() }
            loggingRunCatchingSuspending { MaestraEventManager.eventFlow.emit(MaestraEventManager.appStarted()) }
            requestConfig().join()
        }
    }

    private fun handleInAppShown(
        shownTime: Timestamp,
        renderStartTime: Timestamp,
        preparedTimeMs: Milliseconds,
        inAppMessage: InAppType,
        tags: Map<String, String>?
    ) {
        val renderTime = shownTime - renderStartTime
        maestraLogI("Render time is ${renderTime.ms}ms, prepared time is ${preparedTimeMs.interval}ms")
        val timeToDisplay = (preparedTimeMs.interval + renderTime.ms).millisToTimeSpan()
        inAppInteractor.saveShownInApp(inAppMessage.inAppId, shownTime.ms, timeToDisplay, tags)
    }

    companion object
}
