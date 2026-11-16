package io.maestra.mobile_sdk

import androidx.test.platform.app.InstrumentationRegistry
import io.maestra.mobile_sdk.managers.SharedPreferencesManager
import io.maestra.mobile_sdk.repository.MaestraDatabase

fun clearPreferences() = SharedPreferencesManager.deleteAll()

fun setDatabaseTestMode(isTestMode: Boolean) {
    MaestraDatabase.isTestMode = isTestMode
}

fun initCoreComponents() {
    // for cancel method after test
    Maestra.initComponents(InstrumentationRegistry.getInstrumentation().targetContext)
}
