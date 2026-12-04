@file:Suppress("DEPRECATION")

package io.maestra.mobile_sdk

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.work.WorkerFactory
import io.maestra.common.MaestraCommon
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.embedded.EmbeddedBlocksRegistry
import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.MobileConfigRepository
import io.maestra.mobile_sdk.inapp.presentation.InAppCallback
import io.maestra.mobile_sdk.inapp.presentation.InAppMessageManager
import io.maestra.mobile_sdk.logger.*
import io.maestra.mobile_sdk.managers.*
import io.maestra.mobile_sdk.models.*
import io.maestra.mobile_sdk.models.operation.OperationBody
import io.maestra.mobile_sdk.models.operation.request.OperationBodyRequestBase
import io.maestra.mobile_sdk.models.operation.response.OperationResponse
import io.maestra.mobile_sdk.models.operation.response.OperationResponseBase
import io.maestra.mobile_sdk.pushes.*
import io.maestra.mobile_sdk.pushes.handler.MaestraMessageHandler
import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageFailureHandler
import io.maestra.mobile_sdk.pushes.handler.image.MaestraImageLoader
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.*
import io.maestra.mobile_sdk.utils.MaestraUtils.Stopwatch
import com.jakewharton.threetenabp.AndroidThreeTen
import kotlinx.coroutines.*
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Date
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@SuppressWarnings("deprecated")
public object Maestra : MaestraLog {

    /**
     * Factory for custom initialisation of WorkManager
     *
     * You don't need this if you are using default WorkManager initialisation
     *
     * If you disabled automatic initialisation, add this factory to your DelegatingWorkerFactory
     * in place, where you register your factories
     *
     * Example:
     *
     * override fun getWorkManagerConfiguration() = Configuration.Builder()
     *     .setWorkerFactory(
     *         DelegatingWorkerFactory().apply {
     *             // your factories
     *             addFactory(Maestra.maestraWorkerFactory) // Maestra SDK factory
     *         }
     *      )
     *     .build()
     */
    public val maestraWorkerFactory: WorkerFactory by lazy { MaestraWorkerFactory }

    private const val OPERATION_NAME_REGEX = "^[A-Za-z0-9-\\.]{1,249}\$"
    private const val DELIVER_TOKEN_DELAY = 1L
    private const val INIT_PUSH_SERVICES_TIMEOUT = 5000L

    public val coroutineExceptionHandler: CoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        MaestraLoggerImpl.e(Maestra, "Maestra caught unhandled error", throwable)
    }
    private val initScope = createMaestraScope()
    internal var maestraScope = createMaestraScope()
        private set

    internal var eventScope = createMaestraScope(Dispatchers.IO)
        private set

    private val tokenCallbacks = ConcurrentHashMap<String, (String?) -> Unit>()
    private val deviceUuidCallbacks = ConcurrentHashMap<String, (String) -> Unit>()

    private val lifecycleManager: LifecycleManager? get() = LifecycleManager.instance

    private val userVisitManager: UserVisitManager by maestraInject { userVisitManager }
    private val timeProvider by maestraInject { timeProvider }
    private val trackingIdsResolver by maestraInject { trackingIdsResolver }

    internal var pushServiceHandlers: List<PushServiceHandler> = listOf()

    private var pushConverters: List<PushConverter> by SingleInitDelegate()

    internal val configuredTrackingIdTypes: Set<String>?
        get() = trackingIdTypesOf(configured = pushConverters, live = pushServiceHandlers)

    private val inAppMessageManager: InAppMessageManager by maestraInject { inAppMessageManager }

    private val getDeviceIdMutex = Mutex()
    private val inAppMutex = Mutex()
    private val mutexUpdateAppInfo: Mutex = Mutex()
    private val pushServiceMutex = Mutex()

    private val firstInitCall: AtomicBoolean = AtomicBoolean(true)

    private val migrationManager: MigrationManager by maestraInject { migrationManager }

    private val sessionStorageManager: SessionStorageManager by maestraInject { sessionStorageManager }

    private val embeddedBlocksRegistry: EmbeddedBlocksRegistry? by maestraInject { embeddedBlocksRegistryIfCreated }

    /**
     * Allows you to specify additional components for message handling
     * when calling the [handleRemoteMessage] function.
     *
     * Standard image failure handling strategies:
     *  - applyDefaultStrategy (Used by default)
     *  - applyDefaultAndRetryStrategy
     *  - retryOrCancelStrategy
     *  - retryOrDefaultStrategy
     *  - cancellationStrategy
     * See [MaestraImageFailureHandler] for more information.
     *
     *
     * Example:
     *
     *  class App : Application {
     *
     *      override fun onCreate() {
     *          ...
     *          val defaultImage = ContextCompat.getDrawable(this, R.drawable.ic_placeholder)?.toBitmap()
     *          Maestra.setMessageHandling(
     *              imageLoader = MaestraImageLoader.default(),
     *              imageFailureHandler = MaestraImageFailureHandler.applyDefaultAndRetryStrategy(
     *                  maxAttempts = 5,
     *                  delay = 3_000,
     *                  defaultImage = defaultImage,
     *              )
     *          )
     *          ...
     *      }
     *  }
     *
     * @see MaestraImageLoader
     * @see MaestraImageFailureHandler
     * @see handleRemoteMessage
     */
    public fun setMessageHandling(
        imageFailureHandler: MaestraImageFailureHandler = PushNotificationManager.messageHandler.imageFailureHandler,
        imageLoader: MaestraImageLoader = PushNotificationManager.messageHandler.imageLoader,
    ) {
        MaestraLoggerImpl.d(
            this, "setMessageHandling " +
                "imageFailureHandler: ${imageFailureHandler.javaClass.simpleName}, " +
                "imageLoader: ${imageLoader.javaClass.simpleName}"
        )
        PushNotificationManager.messageHandler = MaestraMessageHandler(
            imageFailureHandler = imageFailureHandler,
            imageLoader = imageLoader,
        )
    }

    /**
     * Subscribe to gets token from push service used by SDK
     *
     * @param subscription - invocation function with push token
     * @return String identifier of subscription
     * @see disposePushTokenSubscription
     */
    @Deprecated(
        message = "Use subscribePushTokens instead",
        level = DeprecationLevel.ERROR,
        replaceWith = ReplaceWith("subscribePushTokens"),
    )
    public fun subscribeFmsToken(subscription: (String?) -> Unit): String {
        logW("Called subscribeFmsToken")
        return subscribePushToken(subscription)
    }

    /**
     * Subscribe to gets token from push service used by SDK
     *
     * @param subscription - invocation function with push token
     * @return String identifier of subscription
     * @see disposePushTokenSubscription
     */
    @Deprecated(
        message = "Use subscribePushTokens instead",
        level = DeprecationLevel.WARNING,
        replaceWith = ReplaceWith("subscribePushTokens"),
    )
    public fun subscribePushToken(subscription: (String?) -> Unit): String {
        logW("Called subscribePushToken")
        val subscriptionId = "Subscription-${UUID.randomUUID()} " +
            "(USE THIS ONLY TO UNSUBSCRIBE FROM 'PushToken' " +
            "IN Maestra.disposePushTokenSubscription(...))"

        if (SharedPreferencesManager.isInitialized() && !MaestraPreferences.isFirstInitialize) {
            subscription.invoke(
                MaestraPreferences.pushTokens
                    .entries
                    .takeIf { it.isNotEmpty() }
                    ?.maxBy { it.value.updateDate }
                    ?.value
                    ?.token
            )
        } else {
            tokenCallbacks[subscriptionId] = subscription
        }

        return subscriptionId
    }

    /**
     * Subscribe to gets tokens from push services used by SDK
     *
     * @param subscription - invocation function with json object with push tokens
     * example: {"FCM":"token1"}
     * @return String identifier of subscription
     * @see disposePushTokenSubscription
     */
    public fun subscribePushTokens(subscription: (String?) -> Unit): String {
        logI("Called subscribePushTokens")
        val subscriptionId = "Subscription-${UUID.randomUUID()} " +
            "(USE THIS ONLY TO UNSUBSCRIBE FROM 'PushToken' " +
            "IN Maestra.disposePushTokenSubscription(...))"

        val getPushTokens: (String?) -> Unit = {
            subscription(
                MaestraPreferences
                    .pushTokens
                    .mapValues { it.value.token }
                    .toPreferences()
            )
        }
        if (SharedPreferencesManager.isInitialized() && !MaestraPreferences.isFirstInitialize) {
            getPushTokens.invoke(subscriptionId)
        } else {
            tokenCallbacks[subscriptionId] = getPushTokens
        }

        return subscriptionId
    }

    /**
     * Removes push token subscription if it is no longer necessary
     *
     * @param subscriptionId - identifier of the subscription to remove
     */
    @Deprecated(
        message = "Use disposePushTokenSubscription",
        level = DeprecationLevel.ERROR,
        replaceWith = ReplaceWith("disposePushTokenSubscription"),
    )
    public fun disposeFmsTokenSubscription(
        subscriptionId: String,
    ) {
        MaestraLoggerImpl.d(this, "disposeFmsTokenSubscription")
        disposePushTokenSubscription(subscriptionId)
    }

    /**
     * Removes push token subscription if it is no longer necessary
     *
     * @param subscriptionId - identifier of the subscription to remove
     */
    public fun disposePushTokenSubscription(subscriptionId: String) {
        MaestraLoggerImpl.d(this, "disposePushTokenSubscription")
        tokenCallbacks.remove(subscriptionId)
    }

    /**
     * Returns date of push token saving
     */
    @Deprecated(
        message = "Use getPushTokensSaveDate instead",
        level = DeprecationLevel.ERROR,
        replaceWith = ReplaceWith("getPushTokenSaveDate"),
    )
    public fun getFmsTokenSaveDate(): String {
        logW("Used deprecated getFmsTokenSaveDate")

        @Suppress("DEPRECATION_ERROR")
        return getPushTokenSaveDate()
    }

    /**
     * Returns date of push token saving
     */
    @Deprecated(
        message = "Use getPushTokensSaveDate instead",
        level = DeprecationLevel.ERROR,
        replaceWith = ReplaceWith("getPushTokenSaveDate"),
    )
    public fun getPushTokenSaveDate(): String = loggingRunCatching(defaultValue = "") {
        logW("Called getPushTokenSaveDate")
        MaestraPreferences.pushTokens
            .entries
            .maxOf { it.value.updateDate }
            .let { Date(it).toString() }
    }

    /**
     * Returns map of push tokens with providers and save dates
     */
    public fun getPushTokensSaveDate(): Map<String, Long> = loggingRunCatching(defaultValue = emptyMap()) {
        logI("Called getPushTokensSaveDate")
        MaestraPreferences.pushTokens.map { (provider, token) ->
            provider to token.updateDate
        }.toMap()
    }

    /**
     * Returns SDK version
     */
    public fun getSdkVersion(): String = LoggingExceptionHandler.runCatching(defaultValue = "") {
        MaestraLoggerImpl.d(this, "getSdkVersion")
        BuildConfig.VERSION_NAME
    }

    /**
     * Subscribe to gets deviceUUID used by SDK
     *
     * @param subscription - invocation function with deviceUUID
     * @return String identifier of subscription
     * @see disposeDeviceUuidSubscription
     */
    public fun subscribeDeviceUuid(subscription: (String) -> Unit): String {
        MaestraLoggerImpl.d(this, "subscribeDeviceUuid")
        val subscriptionId = "Subscription-${UUID.randomUUID()} " +
            "(USE THIS ONLY TO UNSUBSCRIBE FROM DeviceUuid " +
            "IN Maestra.disposeDeviceUuidSubscription(...))"

        if (SharedPreferencesManager.isInitialized() && !MaestraPreferences.isFirstInitialize) {
            subscription.invoke(MaestraPreferences.deviceUuid)
        } else {
            deviceUuidCallbacks[subscriptionId] = subscription
        }

        return subscriptionId
    }

    /**
     * Removes deviceUuid subscription if it is no longer necessary
     *
     * @param subscriptionId - identifier of the subscription to remove
     */
    public fun disposeDeviceUuidSubscription(subscriptionId: String) {
        MaestraLoggerImpl.d(this, "disposeDeviceUuidSubscription")
        deviceUuidCallbacks.remove(subscriptionId)
    }

    /**
     * Updates push token for SDK
     * Call it from onNewToken in messaging service
     *
     * @param context used to initialize the main tools
     * @param token - token of push service
     */
    @Deprecated(
        message = "Use updatePushToken(context: Context, token: String, services: MaestraPushService)",
        level = DeprecationLevel.ERROR,
        replaceWith = ReplaceWith("this.updatePushToken(context, token, pushService)")
    )
    public fun updatePushToken(context: Context, token: String): Unit = LoggingExceptionHandler.runCatching {
        initComponents(context)
        maestraLogW("Used deprecated updatePushToken. token: $token")
        if (token.trim().isNotEmpty()) {
            if (!MaestraPreferences.isFirstInitialize) {
                maestraScope.launch {
                    pushServiceHandlers.firstOrNull()?.let { handler ->
                        if (pushServiceHandlers.size == 1) {
                            updateAppInfo(context, PushToken(handler.notificationProvider, token))
                        } else {
                            updateAppInfo(context)
                        }
                    }
                }
            } else {
                maestraLogI("updatePushToken. MaestraPreferences.isFirstInitialize == true. Skipping update.")
            }
        }
    }

    /**
     * Updates push token for SDK
     * Call it from onNewToken in messaging service
     *
     * @param context used to initialize the main tools
     * @param token - token of push service
     * @param pushService - the instance of [MaestraPushService], which handles push notifications.
     */
    public fun updatePushToken(context: Context, token: String, pushService: MaestraPushService): Unit =
        loggingRunCatching {
            initComponents(context)
            maestraLogI("updatePushToken token: $token with provider $pushService")

            if (token.trim().isEmpty()) {
                maestraLogW("Token is empty! Skipping update token.")
                return@loggingRunCatching
            }

            if (MaestraPreferences.isFirstInitialize) {
                maestraLogW("Maestra init was never called. Skipping update token.")
                return@loggingRunCatching
            }

            val notificationProvider = pushServiceHandlers.firstOrNull { handler ->
                pushService.tag == handler.notificationProvider
            }

            if (notificationProvider == null) {
                maestraLogW("Unknown token provider ${pushService.tag}. Skipping token update.")
                return@loggingRunCatching
            }

            maestraScope.launch {
                updateAppInfo(context, PushToken(pushService.tag, token))
            }
        }

    /**
     * This method is used to inform when the notification permission status changed to "allowed"
     * @param context current context is used
     **/
    public fun updateNotificationPermissionStatus(context: Context): Unit = LoggingExceptionHandler.runCatching {
        maestraLogI("updateNotificationPermissionStatus was called")
        maestraScope.launch {
            InitializeLock.await(InitializeLock.State.SAVE_MAESTRA_CONFIG)
            updateAppInfo(context)
        }
    }

    /**
     * Creates and deliveries event of "Push delivered". Recommended call this method from
     * background thread.
     *
     * Use this method only if you have custom push handling you don't use [Maestra.handleRemoteMessage].
     * You must not call it otherwise.
     *
     * @param context used to initialize the main tools
     * @param uniqKey - unique identifier of push notification
     */
    public fun onPushReceived(context: Context, uniqKey: String): Unit = LoggingExceptionHandler.runCatching {
        initComponents(context)
        MaestraLoggerImpl.d(this, "onPushReceived. uniqKey: $uniqKey")

        if (!MaestraPreferences.isFirstInitialize) {
            maestraScope.launch {
                updateAppInfo(context)
            }
        }
    }

    /**
     * Creates and deliveries event of "Push clicked". Recommended call this method from background
     * thread.
     *
     * @param context used to initialize the main tools
     * @param uniqKey - unique identifier of push notification
     * @param buttonUniqKey - unique identifier of push notification button
     */
    public fun onPushClicked(
        context: Context,
        uniqKey: String,
        buttonUniqKey: String?,
    ): Unit = LoggingExceptionHandler.runCatching {
        initComponents(context)
        MaestraLoggerImpl.d(this, "onPushClicked. uniqKey: $uniqKey, buttonUniqKey: $buttonUniqKey")
        MaestraEventManager.pushClicked(context, TrackClickData(uniqKey, buttonUniqKey))

        if (!MaestraPreferences.isFirstInitialize) {
            maestraScope.launch {
                updateAppInfo(context)
            }
        }
    }

    /**
     * Creates and deliveries event of "Push clicked".
     * Recommended to be used with Maestra SDK pushes with [handleRemoteMessage] method.
     * Intent should contain "uniq_push_key" and "uniq_push_button_key" (optionally) in order to work correctly
     * Recommended call this method from background thread.
     *
     * @param context used to initialize the main tools
     * @param intent - intent received in app component
     *
     * @return true if Maestra SDK recognises push intent as Maestra SDK push intent
     *         false if Maestra SDK cannot find critical information in intent
     */
    public fun onPushClicked(
        context: Context,
        intent: Intent,
    ): Boolean = LoggingExceptionHandler.runCatching(defaultValue = false) {
        MaestraLoggerImpl.d(this, "onPushClicked with intent")
        intent.getMaestraUniqKeyFromPushIntent()?.let { uniqKey ->
            val pushButtonUniqKey = intent.getMaestraUniqPushButtonKeyFromPushIntent()
            onPushClicked(context, uniqKey, pushButtonUniqKey)
            true
        } ?: false
    }

    /**
     * Initializes the SDK for further work.
     *
     * This method must be called synchronously in onCreate on an application class
     *
     * If you must call it the other way, invoke [Maestra.setPushServiceHandler] in [Application.onCreate] or else pushes won't be shown when application is inactive
     *
     * @param application used to initialize the main tools
     * @param configuration contains the data that is needed to connect to the Maestra
     * @param pushServices list, containing [MaestraPushService]s, i.e.
     * ```
     *     listOf(MaestraFirebase)
     * ```
     */
    @MainThread
    public fun init(
        application: Application,
        configuration: MaestraConfiguration,
        pushServices: List<MaestraPushService>,
    ) {
        logI("Initialization with application started")
        initialize(application, configuration, pushServices)
    }

    /**
     * Initializes the SDK for further work.
     *
     * This method should be called in
     * [Activity.onCreate] and should be used if you're unable to call [Maestra.init] in [Application.onCreate] on an application class
     *
     * If you use this method, invoke [Maestra.setPushServiceHandler] in [Application.onCreate] or else pushes won't be shown when application is inactive
     *
     * @param activity used to initialize the main tools
     * @param configuration contains the data that is needed to connect to the Maestra
     * @param pushServices list, containing [MaestraPushService]s, i.e.
     * ```
     *     listOf(MaestraFirebase)
     * ```
     */
    @MainThread
    public fun init(
        activity: Activity,
        configuration: MaestraConfiguration,
        pushServices: List<MaestraPushService>,
    ) {
        logI("Initialization with activity started")
        initialize(activity, configuration, pushServices)
    }

    private fun initialize(
        context: Context,
        configuration: MaestraConfiguration,
        pushServices: List<MaestraPushService>,
    ): Unit = loggingRunCatching {
        verifyThreadExecution(methodName = "init")
        val currentProcessName = context.getCurrentProcessName()
        if (!context.isMainProcess(currentProcessName)) {
            logW("Skip Maestra init not in main process! Current process $currentProcessName")
            return@loggingRunCatching
        }
        Stopwatch.start(Stopwatch.INIT_SDK)

        initComponents(context.applicationContext)
        // Prewarm stage 1: head start for webview in-apps from the cached config
        // (mirrors the iOS SDK's init-time prewarm; a real show always preempts it).
        MaestraDI.appModule.inAppWebViewPrewarmManager.prewarmOnInit()
        pushConverters = selectPushServiceHandler(pushServices)
        logI(
            "init in $currentProcessName. firstInitCall: ${firstInitCall.get()}, " +
                "configuration: $configuration, pushServices: " +
                pushServices.joinToString(", ") { it.javaClass.simpleName } +
                ", SdkVersion:${getSdkVersion()}, CommonSdkVersion:${MaestraCommon.VERSION_NAME}",
        )

        if (!firstInitCall.get()) {
            InitializeLock.reset(InitializeLock.State.SAVE_MAESTRA_CONFIG)
        } else {
            userVisitManager.saveUserVisit()
        }

        launchInitJob(context, configuration, pushServices)
        setupLifecycleManager(context)
        attachLifecycleCallbacks()
    }

    private fun launchInitJob(
        context: Context,
        configuration: MaestraConfiguration,
        pushServices: List<MaestraPushService>,
    ) {
        initScope.launch {
            InitializeLock.await(InitializeLock.State.MIGRATION)
            val checkResult = checkConfig(configuration)
            val validatedConfiguration = validateConfiguration(configuration)
            DbManager.saveConfigurations(Configuration(configuration))
            MaestraPreferences.shouldCollectTrackingIds =
                !validatedConfiguration.disableTrackingIds
            logI("init. checkResult: $checkResult")
            if (checkResult != ConfigUpdate.NOT_UPDATED && !MaestraPreferences.isFirstInitialize) {
                logI("init. softReinitialization")
                softReinitialization(context.applicationContext)
            }

            if (checkResult == ConfigUpdate.UPDATED) {
                setPushServiceHandler(context, pushServices)
                firstInitialization(context.applicationContext, validatedConfiguration)
            } else {
                maestraScope.launch {
                    setPushServiceHandler(context, pushServices)
                }
                MaestraEventManager.sendEventsIfExist(context.applicationContext)
            }
            MaestraPreferences.uuidDebugEnabled = configuration.uuidDebugEnabled
        }.initState(InitializeLock.State.SAVE_MAESTRA_CONFIG)
            .invokeOnCompletion { throwable ->
                if (throwable == null && firstInitCall.get()) {
                    val activity = context as? Activity
                    if (activity != null && lifecycleManager?.isCurrentActivityResumed == true) {
                        inAppMessageManager.registerCurrentActivity(activity)
                        maestraScope.launch {
                            inAppMutex.withLock {
                                logI("Start inapp manager after init. firstInitCall: ${firstInitCall.get()}")
                                if (!firstInitCall.getAndSet(false)) return@launch
                                inAppMessageManager.listenEventAndInApp()
                                inAppMessageManager.initLogs()
                                MaestraEventManager.eventFlow.emit(MaestraEventManager.appStarted())
                                inAppMessageManager.requestConfig().join()
                            }
                        }
                    }
                }
            }
    }

    private fun setupLifecycleManager(context: Context) {
        if (LifecycleManager.isRegister) {
            if (!firstInitCall.get()) {
                lifecycleManager?.scheduleReinitTrackVisit()
            }
            return
        }

        logW("Register LifecycleManager (startup initializer not found)")
        LifecycleManager.register(context)
    }

    private fun attachLifecycleCallbacks() {
        lifecycleManager?.callbacks = object : LifecycleManager.Callbacks {
            override fun onActivityStarted(activity: Activity) {
                UuidCopyManager.onAppMovedToForeground(activity)
                val appContext = activity.applicationContext
                maestraScope.launch {
                    if (!MaestraPreferences.isFirstInitialize) {
                        updateAppInfo(appContext)
                    }
                }
            }

            override fun onActivityPaused(activity: Activity) {
                inAppMessageManager.onPauseCurrentActivity(activity)
            }

            override fun onActivityResumed(activity: Activity) {
                inAppMessageManager.onResumeCurrentActivity(activity)
                if (firstInitCall.get()) {
                    maestraScope.launch {
                        InitializeLock.await(InitializeLock.State.SAVE_MAESTRA_CONFIG)
                        inAppMutex.withLock {
                            logI("Start in-app manager after resume activity. firstInitCall: ${firstInitCall.get()}")
                            if (!firstInitCall.getAndSet(false)) return@launch
                            inAppMessageManager.listenEventAndInApp()
                            inAppMessageManager.initLogs()
                            MaestraEventManager.eventFlow.emit(MaestraEventManager.appStarted())
                            inAppMessageManager.requestConfig().join()
                        }
                    }
                }
            }

            override fun onActivityStopped(activity: Activity) {
                inAppMessageManager.onStopCurrentActivity(activity)
            }

            override fun onAppMovedToBackground() {
                sessionStorageManager.onAppLeftForeground()
            }

            override fun onAppReturnHandled() {
                sessionStorageManager.onReturnChecked()
                embeddedBlocksRegistry?.onReturnCheckOver()
            }

            override fun onActivityResumedWhenNoneWas(activity: Activity) {
                embeddedBlocksRegistry?.onAppResumedOn(activity)
            }

            override fun onTrackVisitReady(source: String?, requestUrl: String?) {
                sessionStorageManager.onTrackVisit(source, requestUrl)
                eventScope.launch {
                    InitializeLock.await(InitializeLock.State.SAVE_MAESTRA_CONFIG)
                    sendTrackVisitEvent(
                        MaestraDI.appModule.appContext,
                        source,
                        requestUrl,
                    )
                }
            }
        }
    }

    /**
     * Initializes the SDK for further work.
     *
     * We recommend calling it synchronously in onCreate on an application class
     *
     * If you must call it the other way, invoke [Maestra.setPushServiceHandler] in [Application.onCreate] or else pushes won't be shown when application is inactive
     *
     * @param context used to initialize the main tools
     * @param configuration contains the data that is needed to connect to the Maestra
     * @param pushServices list, containing [MaestraPushService]s, i.e.
     * ```
     *     listOf(MaestraFirebase)
     * ```
     * @Deprecated Use either [Maestra.init] with application parameter or [Maestra.init] with activity parameter
     */
    @Deprecated(
        "Use either Maestra.init with application parameter or Maestra.init with activity parameter"
    )
    public fun init(
        context: Context,
        configuration: MaestraConfiguration,
        pushServices: List<MaestraPushService>,
    ) {
        logW("Use either Maestra.init with application parameter or Maestra.init with activity parameter")
        initialize(context = context, configuration = configuration, pushServices = pushServices)
    }

    /**
     * Registers a callback for InApp messages.
     *
     * Call this method after [Maestra.init]. The SDK holds a **strong reference** to
     * [inAppCallback], so the callback persists until explicitly replaced or removed via
     * [unregisterInAppCallback].
     *
     * Calling this method again replaces the previously registered callback.
     *
     * **Application-level callback (recommended):**
     * Register once in `Application.onCreate` with a callback that does not reference any
     * Activity. No cleanup needed.
     * ```kotlin
     * class MyApp : Application() {
     *     override fun onCreate() {
     *         super.onCreate()
     *         Maestra.init(...)
     *         Maestra.registerInAppCallback(MyGlobalInAppCallback())
     *     }
     * }
     * ```
     *
     * **Per-screen callback:**
     * If different screens require different callback behavior and the callback captures an
     * Activity reference, use `onResume`/`onPause` — **not** `onCreate`/`onDestroy`.
     * Android guarantees that `onPause` of the current Activity is called before `onResume`
     * of the next, so callbacks never overlap and the Activity reference is always cleared
     * before the Activity can be garbage-collected.
     * ```kotlin
     * override fun onResume() {
     *     super.onResume()
     *     Maestra.registerInAppCallback(myScreenCallback)
     * }
     * override fun onPause() {
     *     super.onPause()
     *     Maestra.unregisterInAppCallback()
     * }
     * ```
     *
     * @param inAppCallback the callback implementation to register
     **/
    public fun registerInAppCallback(inAppCallback: InAppCallback) {
        maestraLogI("InApp callback registered: ${inAppCallback::class.simpleName}")
        inAppMessageManager.registerInAppCallback(inAppCallback)
    }

    /**
     * Unregisters the current InApp message callback and restores the default SDK behavior.
     *
     * The default behavior handles URL redirects, deep links, payload copying, and logging
     * automatically — the same actions performed when no custom callback is registered.
     *
     * **When to call:**
     * Only needed for per-screen callbacks registered in `onResume`. Call in the corresponding
     * `onPause` to release the Activity reference and restore default behavior while another
     * screen is in the foreground.
     *
     * Not needed if the callback was registered at the Application level and does not
     * reference any Activity.
     *
     * @see registerInAppCallback
     **/
    public fun unregisterInAppCallback() {
        maestraLogI("InApp callback unregistered, default behavior restored")
        inAppMessageManager.unregisterInAppCallback()
    }

    /**
     * Method to initialise push services
     *
     * You must call this method in onCreate in your Application class if you call [Maestra.init] not there
     *
     * @param context used to initialize the main tools
     * @param pushServices list, containing [MaestraPushService]s, i.e.
     * ```
     *     listOf(MaestraFirebase)
     * ```
     */
    @MainThread
    public fun initPushServices(
        context: Context,
        pushServices: List<MaestraPushService>,
    ) {
        verifyThreadExecution(methodName = "initPushServices")
        initComponents(context)
        pushConverters = selectPushServiceHandler(pushServices)
        maestraScope.launch {
            InitializeLock.await(InitializeLock.State.MIGRATION)
            setPushServiceHandler(context, pushServices)
        }
    }

    private suspend fun setPushServiceHandler(
        context: Context,
        pushServices: List<MaestraPushService>,
    ): Unit = loggingRunCatchingSuspending {
        if (pushServices.isEmpty()) {
            maestraLogW("initPushServices: Push services list is empty")
            return@loggingRunCatchingSuspending
        }

        if (pushServiceHandlers.isNotEmpty()) {
            maestraLogI("initPushServices: Push services already initialized")
            return@loggingRunCatchingSuspending
        }

        pushServiceMutex.withLock {
            if (pushServiceHandlers.isNotEmpty()) {
                maestraLogI("initPushServices: Push services already initialized")
                return@withLock
            }

            maestraLogI("initPushServices: " + pushServices.joinToString { it.tag })
            Stopwatch.start(Stopwatch.INIT_PUSH_SERVICES)

            pushServiceHandlers = selectPushServiceHandler(pushServices)
                .filter { it.isServiceAvailable(context) }
            dropPushTokensOfUnregisteredProviders()

            pushServiceHandlers.map { handler ->
                maestraScope.async {
                    runCatching {
                        handler.initService(context)
                    }.getOrNull {
                        maestraLogE("initPushServices: ${handler.notificationProvider} failed to initialize", it)
                    }
                }
            }.awaitAllWithTimeout(INIT_PUSH_SERVICES_TIMEOUT)

            maestraLogI("initPushServices completed in " + Stopwatch.stop(Stopwatch.INIT_PUSH_SERVICES))
            maestraScope.launch {
                if (!MaestraPreferences.isFirstInitialize) {
                    updateAppInfo(context)
                }
            }
        }
    }

    private fun createMaestraScope(dispatcher: CoroutineDispatcher = Default) =
        CoroutineScope(
            dispatcher + SupervisorJob() + coroutineExceptionHandler
        )

    private fun selectPushServiceHandler(
        pushServices: List<MaestraPushService>,
    ): List<PushServiceHandler> =
        pushServices
            .map { it.getServiceHandler(MaestraLoggerImpl, LoggingExceptionHandler) }

    /**
     * A token stored by a build with other push providers would otherwise be reported forever:
     * only a registered handler can refresh or revoke the token of its provider.
     */
    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun dropPushTokensOfUnregisteredProviders(): Unit = loggingRunCatching {
        val providers = pushServiceHandlers.map { it.notificationProvider }.toSet()
        if (providers.isEmpty()) return@loggingRunCatching

        val storedTokens = MaestraPreferences.pushTokens
        val keptTokens = storedTokens.filterKeys { it in providers }
        if (keptTokens.size == storedTokens.size) return@loggingRunCatching

        maestraLogI("initPushServices: drop push tokens of unregistered providers ${storedTokens.keys - providers}")
        MaestraPreferences.pushTokens = keptTokens
    }

    /**
     * Send track visit event after link or push was clicked for [Activity] with launchMode equals
     * "singleTop" or "singleTask" or if a client used the [Intent.FLAG_ACTIVITY_SINGLE_TOP] or
     * [Intent.FLAG_ACTIVITY_NEW_TASK]
     * flag when calling {@link #startActivity}.
     *
     * @param intent new intent for activity, which was received in [Activity.onNewIntent] method
     */
    public fun onNewIntent(intent: Intent?): Unit = LoggingExceptionHandler.runCatching {
        maestraLogI("onNewIntent. intent: $intent")
        lifecycleManager?.onNewIntent(intent)
            ?: maestraLogI("onNewIntent. LifecycleManager is not initialized. Skipping.")
    }

    /**
     * Specifies log level for the Maestra SDK
     *
     * @param level - is used for showing Maestra SDK logs starts from [Level]. Default
     * is [Level.WARN]. [Level.NONE] turns off all logs.
     */
    public fun setLogLevel(level: Level) {
        MaestraLoggerImpl.level = level
    }

    /**
     * Creates and deliveries event with specified name and body. Recommended call this method from
     * background thread.
     *
     * @param context current context is used
     * @param operationSystemName the name of asynchronous operation
     * @param operationBody [T] which extends [OperationBody] and will be send as event json body of operation.
     */
    @Deprecated("Used Maestra.executeAsyncOperation with OperationBodyRequestBase")
    public fun <T : OperationBody> executeAsyncOperation(
        context: Context,
        operationSystemName: String,
        operationBody: T,
    ) {
        initComponents(context)
        MaestraLoggerImpl.d(
            this,
            "executeAsyncOperation (deprecated). operationSystemName: $operationSystemName"
        )
        asyncOperation(context, operationSystemName, operationBody)
    }

    /**
     * Creates and deliveries event with specified name and body. Recommended call this method from
     * background thread.
     *
     * @param context current context is used
     * @param operationSystemName the name of asynchronous operation
     * @param operationBody [T] which extends [OperationBodyRequestBase] and will be send as event json body of operation.
     */
    public fun <T : OperationBodyRequestBase> executeAsyncOperation(
        context: Context,
        operationSystemName: String,
        operationBody: T,
    ) {
        initComponents(context)
        MaestraLoggerImpl.d(
            this,
            "executeAsyncOperation. operationSystemName: $operationSystemName"
        )
        asyncOperation(context, operationSystemName, operationBody)
    }

    /**
     * Creates and deliveries event with specified name and body. Recommended call this method from
     * background thread.
     *
     * @param context current context is used
     * @param operationSystemName the name of asynchronous operation
     * @param operationBodyJson event json body of operation.
     */
    public fun executeAsyncOperation(
        context: Context,
        operationSystemName: String,
        operationBodyJson: String,
    ) {
        initComponents(context)
        MaestraLoggerImpl.d(
            this, "executeAsyncOperation (with operationBodyJson). " +
                "operationSystemName: $operationSystemName"
        )
        asyncOperation(context, operationSystemName, operationBodyJson)
    }

    /**
     * Creates and deliveries event synchronously with specified name and body.
     *
     * @param context current context is used
     * @param operationSystemName the name of synchronous operation
     * @param operationBody [T] which extends [OperationBodyRequestBase] and will be send as event json body of operation.
     * @param onSuccess Callback for response typed [OperationResponse] that will be invoked for success response to a given request.
     * @param onError Callback for response typed [MaestraError] and will be invoked for error response to a given request.
     */
    public fun <T : OperationBodyRequestBase> executeSyncOperation(
        context: Context,
        operationSystemName: String,
        operationBody: T,
        onSuccess: (OperationResponse) -> Unit,
        onError: (MaestraError) -> Unit,
    ): Unit = executeSyncOperation(
        context = context,
        operationSystemName = operationSystemName,
        operationBody = operationBody,
        classOfV = OperationResponse::class.java,
        onSuccess = onSuccess,
        onError = onError,
    )

    /**
     * Creates and deliveries event synchronously with specified name and body.
     *
     * @param context current context is used
     * @param operationSystemName the name of synchronous operation
     * @param operationBody [T] which extends [OperationBodyRequestBase] and will be send as event json body of operation.
     * @param classOfV Class type for response object.
     * @param onSuccess Callback for response typed [V] which extends [OperationResponseBase] that will be invoked for success response to a given request.
     * @param onError Callback for response typed [MaestraError] and will be invoked for error response to a given request.
     */
    public fun <T : OperationBodyRequestBase, V : OperationResponseBase> executeSyncOperation(
        context: Context,
        operationSystemName: String,
        operationBody: T,
        classOfV: Class<V>,
        onSuccess: (V) -> Unit,
        onError: (MaestraError) -> Unit,
    ) {
        initComponents(context)
        MaestraLoggerImpl.d(
            this, "executeSyncOperation. " +
                "operationSystemName: $operationSystemName, classOfV: ${classOfV.simpleName}"
        )
        if (validateOperation(operationSystemName)) {
            maestraScope.launch {
                InitializeLock.await(InitializeLock.State.APP_STARTED)

                MaestraEventManager.syncOperation(
                    name = operationSystemName,
                    body = operationBody,
                    classOfV = classOfV,
                    onSuccess = onSuccess,
                    onError = onError,
                )
            }
        }
    }

    /**
     * Creates and deliveries event synchronously with specified name and body.
     *
     * @param context current context is used
     * @param operationSystemName the name of synchronous operation
     * @param operationBodyJson event json body of operation.
     * @param onSuccess Callback that will be invoked for success response to a given request.
     * @param onError Callback for response typed [MaestraError] and will be invoked for error response to a given request.
     */
    public fun executeSyncOperation(
        context: Context,
        operationSystemName: String,
        operationBodyJson: String,
        onSuccess: (String) -> Unit,
        onError: (MaestraError) -> Unit,
    ) {
        initComponents(context)
        MaestraLoggerImpl.d(
            this, "executeSyncOperation (with operationBodyJson). " +
                "operationSystemName: $operationSystemName, operationBodyJson: $operationBodyJson"
        )
        if (validateOperation(operationSystemName)) {
            maestraScope.launch {
                InitializeLock.await(InitializeLock.State.APP_STARTED)
                MaestraEventManager.syncOperation(
                    name = operationSystemName,
                    bodyJson = operationBodyJson,
                    onSuccess = onSuccess,
                    onError = onError,
                )
            }
        }
    }

    /**
     * Handles only Maestra notification message from [FirebaseMessagingService].
     *
     * @param context context used for Maestra SDK initializing and push notification showing
     * @param message the [MaestraRemoteMessage] received from Firebase
     * @param channelId the id of channel for Maestra pushes
     * @param channelName the name of channel for Maestra pushes
     * @param pushSmallIcon icon for push notification as drawable resource
     * @param channelDescription the description of channel for Maestra pushes. Default is null
     * @param activities map (url mask) -> (Activity class). When clicked on push or button with url, corresponding activity will be opened
     *        Currently supports '*' character - indicator of zero or more numerical, alphabetic and punctuation characters
     *        e.g. mask "https://sample.com/" will match only "https://sample.com/" link
     *        whereas mask "https://sample.com/\u002A" will match
     *        "https://sample.com/", "https://sample.com/foo", "https://sample.com/foo/bar", "https://sample.com/foo?bar=baz" and other masks
     * @param defaultActivity default activity to be opened if url was not found in [activities]
     *
     * @return true if notification is Maestra push and it's successfully handled, false otherwise.
     */
    @WorkerThread
    public fun handleRemoteMessage(
        context: Context,
        message: Any?,
        channelId: String,
        channelName: String,
        @DrawableRes pushSmallIcon: Int,
        defaultActivity: Class<out Activity>,
        channelDescription: String? = null,
        activities: Map<String, Class<out Activity>>? = null,
    ): Boolean = loggingRunCatching(defaultValue = false) {
        verifyThreadExecution(methodName = "handleRemoteMessage", shouldBeMainThread = false)
        maestraLogI(
            "handleRemoteMessage. channelId: $channelId, " +
                "channelName: $channelName, channelDescription: $channelDescription, " +
                "defaultActivity: ${defaultActivity.simpleName}, " +
                "activities: ${
                    activities?.map {
                        "${it.key}: ${it.value.simpleName}"
                    }?.joinToString(", ")
                }"
        )
        if (message == null) {
            logI("Cannot handle null message")
            return@loggingRunCatching false
        }
        if (pushConverters.isEmpty()) {
            logW("No push converters found")
        }
        val convertedMessage = when (message) {
            is MaestraRemoteMessage -> message
            else -> pushConverters.firstNotNullOfOrNull { handler ->
                handler.convertToRemoteMessage(message)
            }
        }
        if (convertedMessage == null) {
            logW("Cannot convert message: $message")
            return@loggingRunCatching false
        } else {
            logI("Try to handle converted message: $convertedMessage")
        }

        runBlocking(maestraScope.coroutineContext) {
            PushNotificationManager.handleRemoteMessage(
                context = context,
                remoteMessage = convertedMessage,
                channelId = channelId,
                channelName = channelName,
                pushSmallIcon = pushSmallIcon,
                channelDescription = channelDescription,
                activities = activities,
                defaultActivity = defaultActivity,
            )
        }
    }

    /**
     * Retrieves url from intent generated by notification manager
     *
     * @param intent an intent sent by SDK and received in activity
     * @return url associated with the push intent or null if there is none
     */
    public fun getUrlFromPushIntent(
        intent: Intent?,
    ): String? {
        MaestraLoggerImpl.d(this, "getUrlFromPushIntent. intent: $intent")
        return intent?.let(PushNotificationManager::getUrlFromPushIntent)
    }

    /**
     * Retrieves payload from intent generated by notification manager
     *
     * @param intent an intent sent by SDK and received in activity
     * @return payload delivered in push or null if there is none
     */
    public fun getPayloadFromPushIntent(
        intent: Intent?,
    ): String? {
        MaestraLoggerImpl.d(this, "getPayloadFromPushIntent. intent: $intent")
        return intent?.let(PushNotificationManager::getPayloadFromPushIntent)
    }

    /**
     * Writes a log message to the Maestra SDK logging system with the specified log level.
     * This method should be used only after the Maestra SDK has been initialized by calling `Maestra.init`.
     * Otherwise, the logs will not be recorded.
     * This method takes a log message and a log level, and routes the message to the appropriate
     * @param message The message to be logged.
     * @param logLevel The severity level of the log message. See [Level].
     */
    public fun writeLog(message: String, logLevel: Level) {
        when (logLevel) {
            Level.VERBOSE -> maestraLogD(message = message)
            Level.DEBUG -> maestraLogD(message = message)
            Level.INFO -> maestraLogI(message = message)
            Level.WARN -> maestraLogW(message = message)
            Level.ERROR -> maestraLogE(message = message)
            Level.NONE -> maestraLogD(message = message)
        }
    }

    private fun deliverToken(tokens: PushTokenMap) {
        Executors.newSingleThreadScheduledExecutor().schedule({
            tokenCallbacks.keys.asIterable().forEach { key ->
                tokenCallbacks[key]?.invoke(tokens.entries.firstOrNull()?.value)
                tokenCallbacks.remove(key)
            }
        }, DELIVER_TOKEN_DELAY, TimeUnit.SECONDS)
    }

    internal fun initComponents(context: Context) {
        MaestraDI.init(context.applicationContext)
        AndroidThreeTen.init(context)
        SharedPreferencesManager.with(context)
        DbManager.init(context)

        maestraScope.launch {
            migrationManager.migrateAll()
        }
    }

    private fun <T> asyncOperation(
        context: Context,
        operationSystemName: String,
        operationBody: T,
    ) = LoggingExceptionHandler.runCatching {
        asyncOperation(
            context,
            operationSystemName,
            MaestraEventManager.operationBodyJson(operationBody),
        )
    }

    private fun asyncOperation(
        context: Context,
        operationSystemName: String,
        operationBodyJson: String,
    ) {
        MaestraLoggerImpl.d(this, "asyncOperation. operationBodyJson: $operationBodyJson")
        if (validateOperation(operationSystemName)) {
            initScope.launch {
                InitializeLock.await(InitializeLock.State.APP_STARTED)
                MaestraEventManager.asyncOperation(context, operationSystemName, operationBodyJson)
            }
        }
    }

    private fun validateOperation(
        operationSystemName: String,
    ) = LoggingExceptionHandler.runCatching(defaultValue = false) {
        if (operationSystemName.matches(OPERATION_NAME_REGEX.toRegex())) {
            return@runCatching true
        } else {
            MaestraLoggerImpl.w(
                this,
                "Operation name is incorrect. It should contain only latin letters, number, '-' or '.' and length from 1 to 250.",
            )
            return@runCatching false
        }
    }

    private suspend fun getDeviceId(
        context: Context,
    ): String {
        getDeviceIdMutex.withLock {
            return MaestraPreferences.deviceUuid.ifEmpty {
                val adidResult = maestraScope.async {
                    pushServiceHandlers.firstNotNullOfOrNull { handler ->
                        handler.getAdsIdentification(context)
                    }
                }.await() ?: generateRandomUuid()

                MaestraPreferences.deviceUuid = adidResult
                adidResult
            }
        }
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal suspend fun firstInitialization(
        context: Context,
        configuration: MaestraConfiguration,
    ) = loggingRunCatchingSuspending {
        val pushTokens: PushTokenMap = getPushTokens(context, emptyMap())

        val isNotificationEnabled = PushNotificationManager.isNotificationsEnabled(context)
        val deviceUuid = getDeviceId(context)
        val instanceId = generateRandomUuid()

        logI(
            "First SDK initialization with deviceUuid: $deviceUuid, " +
                "pushTokens: $pushTokens, " +
                "isNotificationEnabled: $isNotificationEnabled"
        )

        val timezone = TimeZone.getDefault().id.takeIf { configuration.shouldCreateCustomer }
        val trackingIds = trackingIdsResolver.resolve(context)
        val initData = InitData(
            installationId = configuration.previousInstallationId,
            externalDeviceUUID = configuration.previousDeviceUUID,
            isNotificationsEnabled = isNotificationEnabled,
            subscribe = configuration.subscribeCustomerIfCreated,
            instanceId = instanceId,
            ianaTimeZone = timezone,
            tokens = pushTokens.toTokenData(),
            trackingIds = trackingIds,
        )

        MaestraPreferences.pushTokens = pushTokens.mapValues {
            PrefPushToken(it.value, Date().time)
        }
        MaestraPreferences.isNotificationEnabled = isNotificationEnabled
        MaestraPreferences.instanceId = instanceId

        if (MaestraPreferences.firstInitializationTime == null) {
            MaestraPreferences.firstInitializationTime = timeProvider.currentTimestamp()
                .convertToIso8601String()
        }

        MaestraEventManager.appInstalled(context, initData, configuration.shouldCreateCustomer)
        trackingIdsResolver.markSent(trackingIds)

        deliverDeviceUuid(deviceUuid)
        deliverToken(pushTokens)
    }

    internal suspend fun updateAppInfo(
        context: Context,
        pushToken: PushToken? = null,
    ): Unit = loggingRunCatchingSuspending {
        mutexUpdateAppInfo.withLock {
            val prefsPushTokens = MaestraPreferences.pushTokens
            val savedPushTokens = prefsPushTokens.mapValues { it.value.token }
            val savedIsNotificationEnabled = MaestraPreferences.isNotificationEnabled

            val pushTokens: PushTokenMap =
                if (pushToken != null && pushToken.token == savedPushTokens[pushToken.provider]) {
                    savedPushTokens
                } else {
                    savedPushTokens + getPushTokens(context, savedPushTokens)
                }

            val isNotificationEnabled = PushNotificationManager.isNotificationsEnabled(context)

            val trackingIds = trackingIdsResolver.resolve(context)
            val isTrackingIdsChanged = trackingIdsResolver.hasChanged(trackingIds)

            if (pushTokens == savedPushTokens &&
                isNotificationEnabled == savedIsNotificationEnabled &&
                !isTrackingIdsChanged
            ) {
                return@loggingRunCatchingSuspending
            }

            maestraLogI(
                "updateAppInfo. pushToken: $pushTokens, isNotificationEnabled: $isNotificationEnabled, " +
                    "old isNotificationEnabled: $savedIsNotificationEnabled, " +
                    "isTrackingIdsChanged: $isTrackingIdsChanged"
            )
            val initData = UpdateData(
                isNotificationsEnabled = isNotificationEnabled,
                instanceId = MaestraPreferences.instanceId,
                version = MaestraPreferences.infoUpdatedVersion,
                tokens = pushTokens.toTokenData(),
                trackingIds = trackingIds,
            )

            MaestraEventManager.appInfoUpdate(context, initData)
            trackingIdsResolver.markSent(trackingIds)

            if (isNotificationEnabled != savedIsNotificationEnabled) {
                MaestraPreferences.isNotificationEnabled = isNotificationEnabled
            }
            if (pushTokens != savedPushTokens) {
                MaestraPreferences.pushTokens = pushTokens.mapValues { (provider, token) ->
                    val prefsToken = prefsPushTokens[provider]
                    PrefPushToken(
                        token,
                        if (token != prefsToken?.token) Date().time else prefsToken.updateDate
                    )
                }
            }
        }
    }

    private fun checkConfig(
        newConfiguration: MaestraConfiguration,
    ): ConfigUpdate = LoggingExceptionHandler.runCatching(ConfigUpdate.UPDATED) {
        MaestraLoggerImpl.d(
            this, "checkConfig. " +
                "isFirstInitialize: ${MaestraPreferences.isFirstInitialize}"
        )
        if (MaestraPreferences.isFirstInitialize) {
            ConfigUpdate.UPDATED
        } else {
            DbManager.getConfigurations()?.let { currentConfiguration ->
                val isUrlChanged = newConfiguration.domain != currentConfiguration.domain
                val isEndpointChanged =
                    newConfiguration.endpointId != currentConfiguration.endpointId
                val isShouldCreateCustomerChanged =
                    newConfiguration.shouldCreateCustomer != currentConfiguration.shouldCreateCustomer

                MaestraLoggerImpl.d(
                    this, "checkConfig. isUrlChanged: $isUrlChanged, " +
                        "isEndpointChanged: $isEndpointChanged, " +
                        "isShouldCreateCustomerChanged: $isShouldCreateCustomerChanged"
                )
                when {
                    isUrlChanged || isEndpointChanged -> ConfigUpdate.UPDATED
                    !isShouldCreateCustomerChanged -> ConfigUpdate.NOT_UPDATED
                    currentConfiguration.shouldCreateCustomer &&
                        !newConfiguration.shouldCreateCustomer -> ConfigUpdate.UPDATED_SCC

                    else -> ConfigUpdate.UPDATED
                }
            } ?: ConfigUpdate.UPDATED
        }
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun softReinitialization(
        context: Context,
    ) {
        MaestraDI.appModule.inAppWebViewPrewarmManager.terminate()
        maestraScope.cancel()
        DbManager.removeAllEventsFromQueue()
        BackgroundWorkManager.cancelAllWork(context)
        MaestraDI.appModule.deliveryPauseManager.reset()
        MaestraPreferences.resetAppInfoUpdated()
        maestraScope = createMaestraScope()
        val mobileConfigRepository = MaestraDI.appModule.mobileConfigRepositoryIfCreated
        mobileConfigRepository?.startListening()
        MaestraDI.appModule.embeddedBlocksRegistryIfCreated?.startListening()
        restartAwaitedConfigDownload(mobileConfigRepository) { inAppMessageManager }
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun restartAwaitedConfigDownload(
        repository: MobileConfigRepository?,
        inAppManager: () -> InAppMessageManager,
    ) {
        if (repository?.abandonAwaitedDownload() == true) inAppManager().requestConfig()
    }

    private fun sendTrackVisitEvent(
        context: Context,
        @TrackVisitSource source: String? = null,
        requestUrl: String? = null,
    ) = LoggingExceptionHandler.runCatching {
        DbManager.getConfigurations()?.endpointId?.let { endpointId ->
            val applicationContext = context.applicationContext
            val trackVisitData = TrackVisitData(
                ianaTimeZone = TimeZone.getDefault().id,
                endpointId = endpointId,
                source = source,
                requestUrl = requestUrl,
                sdkVersionNumeric = Constants.SDK_VERSION_NUMERIC
            )
            MaestraEventManager.appStarted(applicationContext, trackVisitData)
        }
    }

    private fun deliverDeviceUuid(deviceUuid: String) {
        Executors.newSingleThreadScheduledExecutor().schedule({
            deviceUuidCallbacks.keys.asIterable().forEach { key ->
                deviceUuidCallbacks[key]?.invoke(deviceUuid)
                deviceUuidCallbacks.remove(key)
            }
        }, 1, TimeUnit.SECONDS)
    }

    private fun validateConfiguration(configuration: MaestraConfiguration): MaestraConfiguration {
        val validationErrors = SdkValidation.validateConfiguration(
            domain = configuration.domain,
            endpointId = configuration.endpointId,
            previousDeviceUUID = configuration.previousDeviceUUID,
            previousInstallationId = configuration.previousInstallationId,
            operationsDomain = configuration.operationsDomain,
        )

        return if (validationErrors.isEmpty()) {
            configuration
        } else {
            if (validationErrors.any(SdkValidation.Error::critical)) {
                throw InitializeMaestraException(validationErrors.toString())
            }
            MaestraLoggerImpl.e(this, "Invalid configuration parameters found: $validationErrors")
            val isDeviceIdError = validationErrors.contains(SdkValidation.Error.INVALID_DEVICE_ID)
            val isInstallationIdError = validationErrors.contains(SdkValidation.Error.INVALID_INSTALLATION_ID)
            val isOperationsDomainError = validationErrors.contains(SdkValidation.Error.INVALID_OPERATIONS_DOMAIN)

            configuration.copy(
                previousDeviceUUID = if (isDeviceIdError) "" else configuration.previousDeviceUUID,
                previousInstallationId = if (isInstallationIdError) "" else configuration.previousInstallationId,
                operationsDomain = if (isOperationsDomainError) null else configuration.operationsDomain,
            )
        }
    }

    internal fun generateRandomUuid(): String = UUID.randomUUID().toString()
}
