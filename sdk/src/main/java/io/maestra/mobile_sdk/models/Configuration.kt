package io.maestra.mobile_sdk.models

import android.os.Build
import androidx.room.Entity
import androidx.room.PrimaryKey
import io.maestra.mobile_sdk.BuildConfig
import io.maestra.mobile_sdk.MaestraConfiguration
import io.maestra.mobile_sdk.managers.DbManager.CONFIGURATION_TABLE_NAME

@Entity(tableName = CONFIGURATION_TABLE_NAME)
internal data class Configuration(
    @PrimaryKey val configurationId: Long = 0L,
    val previousInstallationId: String,
    val previousDeviceUUID: String,
    val endpointId: String,
    val domain: String,
    val packageName: String,
    val versionName: String,
    val versionCode: String,
    val subscribeCustomerIfCreated: Boolean,
    val shouldCreateCustomer: Boolean,
    val operationsDomain: String? = null,
    val shouldIncludeVersionCode: Boolean = true,
) {

    internal constructor(maestraConfiguration: MaestraConfiguration) : this(
        previousInstallationId = maestraConfiguration.previousInstallationId,
        previousDeviceUUID = maestraConfiguration.previousDeviceUUID,
        endpointId = maestraConfiguration.endpointId,
        domain = maestraConfiguration.domain,
        packageName = maestraConfiguration.packageName,
        versionName = maestraConfiguration.versionName,
        versionCode = maestraConfiguration.versionCode,
        subscribeCustomerIfCreated = maestraConfiguration.subscribeCustomerIfCreated,
        shouldCreateCustomer = maestraConfiguration.shouldCreateCustomer,
        operationsDomain = maestraConfiguration.operationsDomain,
        shouldIncludeVersionCode = maestraConfiguration.shouldIncludeVersionCode,
    )

    internal val hostAppVersion: String
        get() = if (versionCode.isBlank()) versionName else "$versionName($versionCode)"

    internal val shortHostAppVersion: String
        get() = if (versionCode.isBlank()) versionName else "$versionName-$versionCode"
}

internal fun Configuration.getUserAgent(): String {
    return String.format(
        MaestraRequest.VALUE_USER_AGENT,
        BuildConfig.VERSION_NAME,
        Build.VERSION.RELEASE,
        Build.MANUFACTURER,
        Build.MODEL,
        packageName,
        hostAppVersion,
    )
}

internal fun Configuration.getShortUserAgent(): String {
    return "$packageName/$shortHostAppVersion ${MaestraRequest.USER_AGENT_PRODUCT}/${BuildConfig.VERSION_NAME}"
}
