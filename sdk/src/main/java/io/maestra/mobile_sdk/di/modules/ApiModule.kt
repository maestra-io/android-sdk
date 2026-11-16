package io.maestra.mobile_sdk.di.modules

import io.maestra.mobile_sdk.managers.GatewayManager
import io.maestra.mobile_sdk.network.MaestraServiceGenerator
import com.android.volley.RequestQueue
import com.android.volley.toolbox.Volley

internal fun ApiModule(
    appContextModule: AppContextModule
): ApiModule = object : ApiModule,
    AppContextModule by appContextModule {

    override val gatewayManager by lazy {
        GatewayManager(maestraServiceGenerator)
    }

    override val maestraServiceGenerator by lazy {
        MaestraServiceGenerator(requestQueue)
    }

    override val requestQueue: RequestQueue by lazy {
        Volley.newRequestQueue(appContext)
    }
}
