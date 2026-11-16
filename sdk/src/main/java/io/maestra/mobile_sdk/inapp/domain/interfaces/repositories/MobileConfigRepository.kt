package io.maestra.mobile_sdk.inapp.domain.interfaces.repositories

import io.maestra.mobile_sdk.inapp.domain.models.ABTest
import io.maestra.mobile_sdk.inapp.domain.models.InApp
import io.maestra.mobile_sdk.inapp.domain.models.InAppConfig
import io.maestra.mobile_sdk.inapp.domain.models.OperationName
import io.maestra.mobile_sdk.inapp.domain.models.OperationSystemName
import io.maestra.mobile_sdk.models.ConfigVersion
import io.maestra.mobile_sdk.models.PlaceKey
import io.maestra.mobile_sdk.monitoring.domain.models.LogRequest
import kotlinx.coroutines.flow.Flow

internal class PageConfig(val config: InAppConfig, val isOfEndedSession: Boolean)

internal class InAppsSection(val inApps: List<InApp>?, val configVersion: ConfigVersion)

internal interface MobileConfigRepository {
    fun listenConfigVersions(): Flow<ConfigVersion>

    fun startListening()

    fun hasConfig(): Boolean

    suspend fun fetchMobileConfig()

    suspend fun getInAppsSection(): List<InApp>

    suspend fun getInAppsSectionIfAvailable(placeSystemName: PlaceKey? = null): InAppsSection

    suspend fun getConfigForPageIfAvailable(): PageConfig?

    fun findInAppInCurrentConfig(id: String): InApp?

    suspend fun getMonitoringSection(): List<LogRequest>

    suspend fun getOperations(): Map<OperationName, OperationSystemName>

    suspend fun getABTests(): List<ABTest>

    fun resetCurrentConfig()

    fun abandonAwaitedDownload(): Boolean

    companion object {
        const val CONFIG_NOT_FOUND = 404
    }
}
