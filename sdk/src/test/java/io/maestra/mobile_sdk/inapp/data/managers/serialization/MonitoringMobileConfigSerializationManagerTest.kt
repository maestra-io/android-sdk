package io.maestra.mobile_sdk.inapp.data.managers.serialization

import android.app.Application
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.inapp.data.managers.MobileConfigSerializationManagerImpl
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MonitoringMobileConfigSerializationManagerTest {

    private val manager: MobileConfigSerializationManagerImpl by maestraInject {
        mobileConfigSerializationManager as MobileConfigSerializationManagerImpl
    }

    private val context = mockk<Application>(relaxed = true) {
        every { applicationContext } returns this
    }

    @Before
    fun onTestStart() {
        MaestraDI.init(context)
    }

    @Test
    fun monitoringConfig_shouldParseSuccessfully() {
        // Correct config
        val json = getJson("ConfigParsing/Monitoring/MonitoringConfig.json")
        val config = manager.deserializeMonitoring(json)!!

        assertEquals(2, config.logs?.size)
    }

    @Test
    fun monitoringConfig_withOldDeviceUuidFormat_shouldParseWithNullTarget() {
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsOldDeviceUuidFormat.json")
        val config = manager.deserializeMonitoring(json)!!

        assertEquals(2, config.logs?.size)
        assertNull(config.logs?.first()?.target)
        assertEquals("248eccb79da2bbca61c133c59e4a1516", config.logs?.last()?.target)
    }

    @Test
    fun monitoringConfig_withLogsError_shouldSetMonitoringToNull() {
        // Key is `logsTests` instead of `logs`
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsError.json")
        val config = manager.deserializeMonitoring(json)

        assertNull(config?.logs)
    }

    @Test
    fun monitoringConfig_withLogsTypeError_shouldSetMonitoringToNull() {
        // Type of `logs` is Int instead of
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsTypeError.json")
        val config = manager.deserializeMonitoring(json)

        assertNull(config?.logs)
    }

    @Test
    fun monitoringConfig_withLogsOneElementError_shouldParseSuccessfullyRemainsElements() {
        // Type of `requestId` is Int instead of String
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsOneElementError.json")
        val config = manager.deserializeMonitoring(json)

        assertEquals(1, config?.logs?.size)
    }

    @Test
    fun monitoringConfig_withLogsOneElementTypeError_shouldParseSuccessfullyRemainsElements() {
        // Type of `requestId` is Int instead of String
        mockkObject(MaestraLoggerImpl)
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsOneElementTypeError.json")
        val config = manager.deserializeMonitoring(json)!!

        assertEquals(1, config.logs?.size)
        verify(exactly = 1) { MaestraLoggerImpl.e(any(), "Failed to parse logs block", any()) }
    }

    @Test
    fun monitoringConfig_withLogsTwoElementsError_shouldParseSuccessfullyRemainsElements() {
        // Key is `request` instead of `requestId` and key is `toTest` instead of `to`
        mockkObject(MaestraLoggerImpl)

        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsTwoElementsError.json")
        val config = manager.deserializeMonitoring(json)!!

        assertEquals(0, config.logs?.size)
        verify(exactly = 2) { MaestraLoggerImpl.e(any(), "Failed to parse logs block", any()) }
    }

    @Test
    fun monitoringConfig_withLogsTwoElementsTypeError_shouldParseSuccessfullyRemainsElements() {
        // Type of `requestId` is Int instead of String and type of `from` is Object instead of `String`
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsTwoElementsTypeError.json")
        val config = manager.deserializeMonitoring(json)!!

        assertEquals(0, config.logs?.size)
    }

    @Test
    fun monitoringConfig_withLogsTwoElementsMixedError_shouldParseSuccessfullyRemainsElements() {
        // Type of `requestId` is Int instead of String and key is `fromTest` instead of `from`
        val json = getJson("ConfigParsing/Monitoring/MonitoringLogsElementsMixedError.json")
        val config = manager.deserializeMonitoring(json)

        assertEquals(0, config?.logs?.size)
    }
}
