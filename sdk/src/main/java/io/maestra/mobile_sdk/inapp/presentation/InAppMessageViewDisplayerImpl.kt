package io.maestra.mobile_sdk.inapp.presentation

import android.app.Activity
import android.view.ViewGroup
import io.maestra.mobile_sdk.addUnique
import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.inapp.domain.extensions.executeWithFailureTracking
import io.maestra.mobile_sdk.inapp.domain.extensions.sendPresentationFailure
import io.maestra.mobile_sdk.inapp.domain.interfaces.InAppActionCallbacks
import io.maestra.mobile_sdk.inapp.domain.interfaces.InAppImageSizeStorage
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppFailureTracker
import io.maestra.mobile_sdk.inapp.domain.models.InAppType
import io.maestra.mobile_sdk.inapp.domain.models.InAppTypeWrapper
import io.maestra.mobile_sdk.inapp.presentation.callbacks.*
import io.maestra.mobile_sdk.inapp.presentation.view.ActivityBackPressRegistrar
import io.maestra.mobile_sdk.inapp.presentation.view.BackPressRegistrar
import io.maestra.mobile_sdk.inapp.presentation.view.InAppViewHolder
import io.maestra.mobile_sdk.inapp.presentation.view.ModalWindowInAppViewHolder
import io.maestra.mobile_sdk.inapp.presentation.view.SnackbarInAppViewHolder
import io.maestra.mobile_sdk.inapp.presentation.view.WebViewInAppViewHolder
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.logger.maestraLogW
import io.maestra.mobile_sdk.models.operation.request.FailureReason
import io.maestra.mobile_sdk.root
import io.maestra.mobile_sdk.utils.MaestraUtils.Stopwatch
import io.maestra.mobile_sdk.utils.loggingRunCatching
import com.google.gson.JsonElement
import java.util.LinkedList

internal interface MaestraView {

    val container: ViewGroup

    val backPressRegistrar: BackPressRegistrar

    fun requestPermission()
}

internal class InAppMessageViewDisplayerImpl(
    private val inAppImageSizeStorage: InAppImageSizeStorage
) :
    InAppMessageViewDisplayer {

    companion object {
        internal var isActionExecuted: Boolean = false
    }

    private var currentActivity: Activity? = null

    private val defaultCallback: InAppCallback = ComposableInAppCallback(
        DeepLinkInAppCallback(),
        CopyPayloadInAppCallback(),
        LoggingInAppCallback()
    )

    private var inAppCallback: InAppCallback = defaultCallback

    private val inAppQueue = LinkedList<InAppTypeWrapper<InAppType>>()

    private var currentHolder: InAppViewHolder<*>? = null
    private var pausedHolder: InAppViewHolder<*>? = null
    private val maestraNotificationManager by maestraInject { maestraNotificationManager }
    private val inAppFailureTracker: InAppFailureTracker by maestraInject { inAppFailureTracker }

    private fun isUiPresent(): Boolean = currentActivity?.isFinishing?.not() ?: false

    override fun onResumeCurrentActivity(activity: Activity, isNeedToShow: () -> Boolean, onAppResumed: () -> Unit) {
        maestraLogI("onResumeCurrentActivity: ${activity.hashCode()}")
        currentActivity = activity

        val holder = pausedHolder ?: currentHolder
        if (holder != null) {
            pausedHolder?.wrapper?.let { wrapper ->
                maestraLogI("trying to restore in-app with id ${wrapper.inAppType.inAppId}")
                showInAppMessage(wrapper = wrapper, isRestored = true)
            }
            discardQueue()
        } else {
            tryShowInAppFromQueue(isNeedToShow)
        }
        onAppResumed()
    }

    override fun registerCurrentActivity(activity: Activity) {
        maestraLogI("registerCurrentActivity: ${activity.hashCode()}")
        currentActivity = activity
        tryShowInAppFromQueue { true }
    }

    private fun tryShowInAppFromQueue(isSessionActive: () -> Boolean) {
        if (inAppQueue.isNotEmpty() && !isInAppActive() && isSessionActive()) {
            inAppQueue.pop().let {
                val duration = Stopwatch.track(Stopwatch.INIT_SDK)
                maestraLogI("trying to show in-app with id ${it.inAppType.inAppId} from queue $duration after init")
                showInAppMessage(it)
            }
        }
        discardQueue()
    }

    private fun discardQueue() {
        inAppQueue.forEach { queued -> notifyNotShown(queued) }
        inAppQueue.clear()
    }

    private fun notifyNotShown(wrapper: InAppTypeWrapper<InAppType>) {
        loggingRunCatching { wrapper.inAppActionCallbacks.onInAppNotShown.onNotShown() }
    }

    override fun registerInAppCallback(inAppCallback: InAppCallback) {
        this.inAppCallback = inAppCallback
    }

    override fun unregisterInAppCallback() {
        this.inAppCallback = defaultCallback
    }

    override fun isInAppActive(): Boolean = currentHolder?.isActive == true || pausedHolder != null

    override fun onStopCurrentActivity(activity: Activity) {
        maestraLogI("onStopCurrentActivity: ${activity.hashCode()}")
        pausedHolder?.onStop()
    }

    override fun onPauseCurrentActivity(activity: Activity) {
        maestraLogI("onPauseCurrentActivity: ${activity.hashCode()}")
        if (currentActivity == activity) {
            currentActivity = null
        }
        val holderToPause = currentHolder ?: return
        pausedHolder?.onClose()
        pausedHolder = holderToPause
        currentHolder = null
    }

    override fun tryShowInAppMessage(
        inAppType: InAppType,
        inAppActionCallbacks: InAppActionCallbacks,
        onRenderStart: () -> Unit,
        tags: Map<String, String>?,
    ) {
        val wrapper = InAppTypeWrapper(inAppType, inAppActionCallbacks, onRenderStart, tags)

        if (isUiPresent() && currentHolder == null && pausedHolder == null) {
            val duration = Stopwatch.track(Stopwatch.INIT_SDK)
            maestraLogI("In-app with id ${inAppType.inAppId} is going to be shown immediately $duration after init")
            showInAppMessage(wrapper)
        } else {
            if (currentHolder?.wrapper?.inAppType?.inAppId == wrapper.inAppType.inAppId) {
                maestraLogI(
                    "In-app with id ${inAppType.inAppId} is not added to showing queue as duplicate"
                )
                notifyNotShown(wrapper)
            } else if (inAppQueue.addUnique(wrapper) { it.inAppType.inAppId == wrapper.inAppType.inAppId }) {
                maestraLogI(
                    "In-app with id ${inAppType.inAppId} is added to showing queue and will be shown later"
                )
            } else {
                maestraLogW(
                    "In-app with id ${inAppType.inAppId} already exists in showing queue!"
                )
                notifyNotShown(wrapper)
            }
        }
    }

    override fun showInAppMessageNow(
        inAppType: InAppType,
        inAppActionCallbacks: InAppActionCallbacks,
        onRenderStart: () -> Unit,
        tags: Map<String, String>?,
        extraParams: Map<String, JsonElement>,
    ) {
        if (!isUiPresent()) {
            maestraLogI("No foreground activity to present the requested in-app ${inAppType.inAppId} on, not showing it")
            loggingRunCatching { inAppActionCallbacks.onInAppNotShown.onNotShown() }
            return
        }
        if (isInAppActive()) {
            currentHolder?.let { holder ->
                loggingRunCatching {
                    inAppCallback.onInAppDismissed(holder.wrapper.inAppType.inAppId)
                    holder.wrapper.inAppActionCallbacks.onInAppDismiss.onDismiss()
                }
            }
        }
        pausedHolder?.let { paused ->
            loggingRunCatching {
                inAppCallback.onInAppDismissed(paused.wrapper.inAppType.inAppId)
                paused.wrapper.inAppActionCallbacks.onInAppDismiss.onDismiss()
            }
        }
        closeInApp()
        maestraLogI("In-app with id ${inAppType.inAppId} is going to be shown on request, past the queue and its limits")
        showInAppMessage(
            InAppTypeWrapper(
                inAppType = inAppType,
                inAppActionCallbacks = inAppActionCallbacks,
                onRenderStart = onRenderStart,
                tags = tags,
                extraParams = extraParams,
                isRequestedShow = true,
            )
        )
    }

    private fun showInAppMessage(
        wrapper: InAppTypeWrapper<InAppType>,
        isRestored: Boolean = false,
    ) {
        if (!isRestored) {
            wrapper.onRenderStart()
            isActionExecuted = false
        }
        if (isRestored && tryReattachRestoredInApp(wrapper.inAppType.inAppId)) return
        if (isRestored) {
            pausedHolder?.onClose()
            pausedHolder = null
        }

        val callbackWrapper = InAppCallbackWrapper({ inAppCallback }) {
            wrapper.inAppActionCallbacks.onInAppDismiss.onDismiss()
        }
        val controller = InAppViewHolder.InAppController { closeInAppOf(wrapper) }

        @Suppress("UNCHECKED_CAST")
        currentHolder = when (wrapper.inAppType) {
            is InAppType.WebView -> WebViewInAppViewHolder(
                wrapper = wrapper as InAppTypeWrapper<InAppType.WebView>,
                controller = controller,
                inAppCallback = callbackWrapper
            )

            is InAppType.ModalWindow -> ModalWindowInAppViewHolder(
                wrapper = wrapper as InAppTypeWrapper<InAppType.ModalWindow>,
                controller = controller,
                inAppCallback = callbackWrapper
            )

            is InAppType.Snackbar -> SnackbarInAppViewHolder(
                wrapper = wrapper as InAppTypeWrapper<InAppType.Snackbar>,
                controller = controller,
                inAppCallback = callbackWrapper,
                inAppImageSizeStorage = inAppImageSizeStorage,
                isFirstShow = !isRestored
            )

            is InAppType.Embedded -> {
                maestraLogW(
                    "Embedded in-app ${wrapper.inAppType.inAppId} must never be shown as an overlay, skipping"
                )
                notifyNotShown(wrapper)
                return
            }
        }

        currentActivity?.root?.let { root ->
            inAppFailureTracker.executeWithFailureTracking(
                inAppId = wrapper.inAppType.inAppId,
                failureReason = FailureReason.PRESENTATION_FAILED,
                errorDescription = "Error when trying draw inapp",
                tags = wrapper.tags,
                onFailure = ::closeInApp
            ) {
                currentHolder?.show(createMaestraView(root))
            }
        } ?: run {
            inAppFailureTracker.sendPresentationFailure(
                inAppId = wrapper.inAppType.inAppId,
                errorDescription = "currentRoot is null",
                tags = wrapper.tags
            )
            closeInApp()
        }
    }

    private fun tryReattachRestoredInApp(inAppId: String): Boolean {
        val restoredHolder: InAppViewHolder<*> = pausedHolder
            ?.takeIf { it.canReuseOnRestore(inAppId) }
            ?: return false
        currentHolder = restoredHolder
        pausedHolder = null
        val restoredTags = restoredHolder.wrapper.tags
        val root: ViewGroup = currentActivity?.root ?: run {
            inAppFailureTracker.sendPresentationFailure(
                inAppId = inAppId,
                errorDescription = "failed to reattach inApp: currentRoot is null",
                tags = restoredTags
            )
            closeInApp()
            return true
        }
        inAppFailureTracker.executeWithFailureTracking(
            inAppId = inAppId,
            failureReason = FailureReason.PRESENTATION_FAILED,
            errorDescription = "Error when trying reattach InApp",
            tags = restoredTags,
            onFailure = ::closeInApp,
        ) {
            restoredHolder.reattach(createMaestraView(root))
        }
        return true
    }

    private fun createMaestraView(root: ViewGroup): MaestraView =
        object : MaestraView {
            override val container: ViewGroup = root
            override val backPressRegistrar: BackPressRegistrar =
                ActivityBackPressRegistrar(activityProvider = { currentActivity })

            override fun requestPermission() {
                currentActivity?.let { maestraNotificationManager.requestPermission(activity = it) }
            }
        }

    override fun dismissCurrentInApp() {
        loggingRunCatching {
            if (isInAppActive()) {
                currentHolder?.wrapper?.inAppActionCallbacks
                    ?.copy(onInAppDismiss = { maestraLogI("Do not save the closing timestamp for in-app as it's restored automatically when the session is reopened") })
                    ?.onInAppDismiss
                    ?.onDismiss()
            }
        }
        closeInApp()
    }

    private fun closeInAppOf(wrapper: InAppTypeWrapper<InAppType>) {
        if (wrapper !== currentHolder?.wrapper && wrapper !== pausedHolder?.wrapper) {
            maestraLogI("In-app ${wrapper.inAppType.inAppId} is no longer on screen, its close is ignored")
            return
        }
        closeInApp()
    }

    private fun closeInApp() {
        currentHolder?.let { holder ->
            notifyNotShown(holder.wrapper)
            loggingRunCatching { holder.onClose() }
        }
        currentHolder = null
        pausedHolder?.let { paused ->
            notifyNotShown(paused.wrapper)
            loggingRunCatching { paused.onClose() }
        }
        pausedHolder = null
        discardQueue()
        isActionExecuted = false
    }
}
