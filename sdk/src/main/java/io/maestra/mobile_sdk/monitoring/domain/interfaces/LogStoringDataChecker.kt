package io.maestra.mobile_sdk.monitoring.domain.interfaces

internal interface LogStoringDataChecker {

    fun isDatabaseMemorySizeExceeded(): Boolean
}
