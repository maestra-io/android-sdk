package io.maestra.mobile_sdk.di.modules

import io.maestra.mobile_sdk.embedded.EmbeddedBlockContentStore
import io.maestra.mobile_sdk.embedded.EmbeddedBlocksRegistry
import io.maestra.mobile_sdk.embedded.EmbeddedBlocksRegistryImpl
import io.maestra.mobile_sdk.inapp.presentation.*
import io.maestra.mobile_sdk.inapp.presentation.view.*
import kotlinx.coroutines.Dispatchers

internal fun PresentationModule(
    domainModule: DomainModule,
    monitoringModule: MonitoringModule,
    apiModule: ApiModule,
    dataModule: DataModule,
    appContextModule: AppContextModule
): PresentationModule = object : PresentationModule,
    ApiModule by apiModule,
    DataModule by dataModule,
    DomainModule by domainModule,
    MonitoringModule by monitoringModule,
    AppContextModule by appContextModule {

    override val inAppMessageViewDisplayer by lazy {
        InAppMessageViewDisplayerImpl(inAppImageSizeStorage)
    }

    override val inAppMessageManager by lazy {
        InAppMessageManagerImpl(
            inAppMessageViewDisplayer = inAppMessageViewDisplayer,
            inAppInteractor = inAppInteractor,
            defaultDispatcher = Dispatchers.IO,
            monitoringInteractor = monitoringInteractor,
            sessionStorageManager = sessionStorageManager,
            userVisitManager = userVisitManager,
            inAppMessageDelayedManager = inAppMessageDelayedManager,
            timeProvider = timeProvider,
            featureToggleManager = featureToggleManager
        )
    }
    override val clipboardManager: ClipboardManager by lazy {
        ClipboardManagerImpl(context = appContext)
    }

    override val webPageRegistry: MaestraWebPageRegistry by lazy {
        MaestraWebPageRegistry()
    }

    private val embeddedBlocksRegistryLazy: Lazy<EmbeddedBlocksRegistry> = lazy {
        EmbeddedBlocksRegistryImpl(inAppInteractor = inAppInteractor, monotonicNow = timeProvider::monotonicMillis)
    }

    override val embeddedBlocksRegistry: EmbeddedBlocksRegistry
        get() = embeddedBlocksRegistryLazy.value

    override val embeddedBlocksRegistryIfCreated: EmbeddedBlocksRegistry?
        get() = embeddedBlocksRegistryLazy.takeIf { registry -> registry.isInitialized() }?.value

    override val embeddedBlockContentStore: EmbeddedBlockContentStore by lazy {
        EmbeddedBlockContentStore().also { store -> appContext.registerComponentCallbacks(store) }
    }

    override val activityManager: ActivityManager by lazy {
        ActivityManagerImpl(callbackInteractor = callbackInteractor, context = appContext)
    }

    override val operationTagsResolver: OperationTagsResolver by lazy {
        OperationTagsResolver(mobileConfigRepository, featureToggleManager)
    }

    override val webViewOperationSender: WebViewOperationSender
        get() = MaestraWebViewOperationSender

    override val webViewLinkRouter: WebViewLinkRouter by lazy {
        MaestraWebViewLinkRouter(appContext)
    }

    override val webViewLocalStateStore: WebViewLocalStateStore by lazy {
        WebViewLocalStateStore(appContext)
    }
}
