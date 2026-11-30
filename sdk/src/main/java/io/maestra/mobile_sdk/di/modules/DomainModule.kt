package io.maestra.mobile_sdk.di.modules

import io.maestra.mobile_sdk.abtests.CustomerAbMixer
import io.maestra.mobile_sdk.abtests.CustomerAbMixerImpl
import io.maestra.mobile_sdk.abtests.InAppABTestLogic
import io.maestra.mobile_sdk.inapp.domain.*
import io.maestra.mobile_sdk.inapp.domain.interfaces.interactors.CallbackInteractor
import io.maestra.mobile_sdk.inapp.domain.interfaces.interactors.InAppInteractor
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppEventManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppFilteringManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppFrequencyManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.InAppProcessingManager
import io.maestra.mobile_sdk.managers.UserVisitManager
import io.maestra.mobile_sdk.managers.UserVisitManagerImpl

internal fun DomainModule(
    dataModule: DataModule,
    apiModule: ApiModule
): DomainModule = object : DomainModule,
    DataModule by dataModule,
    ApiModule by apiModule {

    override val inAppInteractor: InAppInteractor by lazy {
        InAppInteractorImpl(
            mobileConfigRepository = mobileConfigRepository,
            inAppRepository = inAppRepository,
            inAppFilteringManager = inAppFilteringManager,
            inAppEventManager = inAppEventManager,
            inAppProcessingManager = inAppProcessingManager,
            inAppABTestLogic = inAppABTestLogic,
            inAppFrequencyManager = inAppFrequencyManager,
            showBudgetManager = showBudgetManager,
            timeProvider = timeProvider,
            sessionStorageManager = sessionStorageManager,
            inAppFailureTracker = inAppFailureTracker,
        )
    }
    override val callbackInteractor: CallbackInteractor by lazy {
        CallbackInteractorImpl(callbackRepository)
    }

    override val inAppProcessingManager: InAppProcessingManager by lazy {
        InAppProcessingManagerImpl(
            inAppGeoRepository = inAppGeoRepository,
            inAppSegmentationRepository = inAppSegmentationRepository,
            inAppTargetingErrorRepository = inAppTargetingErrorRepository,
            inAppContentFetcher = inAppContentFetcher,
            inAppRepository = inAppRepository,
            inAppFailureTracker = inAppFailureTracker,
            featureToggleManager = featureToggleManager
        )
    }

    override val inAppEventManager: InAppEventManager
        get() = InAppEventManagerImpl()

    override val inAppFilteringManager: InAppFilteringManager
        get() = InAppFilteringManagerImpl(
            inAppRepository = inAppRepository
        )

    override val inAppABTestLogic: InAppABTestLogic
        get() = InAppABTestLogic(
            mixer = customerAbMixer,
            repository = mobileConfigRepository
        )

    override val userVisitManager: UserVisitManager
        get() = UserVisitManagerImpl()

    override val inAppFrequencyManager: InAppFrequencyManager
        get() = InAppFrequencyManagerImpl(inAppRepository)

    override val customerAbMixer: CustomerAbMixer
        get() = CustomerAbMixerImpl()
}
