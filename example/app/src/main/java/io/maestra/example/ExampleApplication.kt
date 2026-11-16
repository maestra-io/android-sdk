package io.maestra.example

import android.app.Application
import io.maestra.maestra_firebase.MaestraFirebase
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.MaestraConfiguration
import io.maestra.mobile_sdk.logger.Level


class ExampleApp : Application() {

    companion object {
        private var privateApplication: Application? = null
        val application: Application
            get() = privateApplication!!
    }

    override fun onCreate() {
        super.onCreate()
        privateApplication = this

        //https://developers.maestra.io/docs/android-sdk-initialization
        // Values are injected from example.properties via BuildConfig.
        // To set them manually, replace BuildConfig.MAESTRA_DOMAIN / MAESTRA_ENDPOINT_ID with string literals.
        val domain = BuildConfig.MAESTRA_DOMAIN.ifEmpty { "" } //paste your domain address
        val endpointId = BuildConfig.MAESTRA_ENDPOINT_ID.ifEmpty { "" } //paste your endpointId

        val configuration = MaestraConfiguration.Builder(
            context = applicationContext,
            domain = domain,
            endpointId = endpointId
        )
            .shouldCreateCustomer(true)
            .subscribeCustomerIfCreated(true)
            .build()

        //https://developers.maestra.io/docs/android-sdk-methods#setloglevel
        if (BuildConfig.DEBUG) {
            Maestra.setLogLevel(level = Level.DEBUG)
        }

        //https://developers.maestra.io/docs/android-sdk-methods#initpushservices
        Maestra.initPushServices(
            context = applicationContext,
            pushServices = listOf(MaestraFirebase)
        )
        //https://developers.maestra.io/docs/android-sdk-methods#init
        Maestra.init(
            application = this,
            configuration = configuration,
            pushServices = listOf(MaestraFirebase)
        )

        //https://developers.maestra.io/docs/in-app#android
        chooseInappCallback(selectedInappCallback = RegisterInappCallback.DEFAULT)
        //https://developers.maestra.io/docs/android-sdk-methods#setmessagehandling-since-261
        chooseNotificationImageHandler(selectedImageHandler = NotificationImageHandler.DEFAULT)
    }
}
