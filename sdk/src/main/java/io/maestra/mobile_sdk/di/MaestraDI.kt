package io.maestra.mobile_sdk.di

import android.app.Application
import android.content.Context
import io.maestra.mobile_sdk.di.modules.*
import io.maestra.mobile_sdk.logger.maestraLogD

internal object MaestraDI {

    internal lateinit var appModule: AppModule

    fun isInitialized() = MaestraDI::appModule.isInitialized

    fun init(appContext: Context) {
        if (isInitialized()) return

        maestraLogD("MaestraDI init in ${Thread.currentThread().name}")

        val appContextModule = AppContextModule(
            application = appContext.applicationContext as Application
        )
        val apiModule = ApiModule(
            appContextModule = appContextModule,
        )
        val dataModule = DataModule(
            appContextModule = appContextModule,
            apiModule = apiModule
        )
        val domainModule = DomainModule(
            dataModule = dataModule,
            apiModule = apiModule
        )
        val monitoringModule = MonitoringModule(
            appContextModule = appContextModule,
            dataModule = dataModule,
            apiModule = apiModule,
        )
        val presentationModule = PresentationModule(
            domainModule = domainModule,
            monitoringModule = monitoringModule,
            apiModule = apiModule,
            appContextModule = appContextModule,
            dataModule = dataModule
        )

        appModule = AppModule(
            applicationContextModule = appContextModule,
            apiModule = apiModule,
            dataModule = dataModule,
            domainModule = domainModule,
            monitoringModule = monitoringModule,
            presentationModule = presentationModule,
        )
    }
}
