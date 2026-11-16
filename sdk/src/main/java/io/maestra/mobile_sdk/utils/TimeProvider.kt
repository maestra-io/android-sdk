package io.maestra.mobile_sdk.utils

import android.os.SystemClock
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.models.Timestamp
import io.maestra.mobile_sdk.models.toTimestamp

internal interface TimeProvider {
    fun currentTimeMillis(): Long

    fun currentTimestamp(): Timestamp

    fun elapsedSince(startTimeMillis: Timestamp): Milliseconds

    fun monotonicMillis(): Milliseconds

    fun monotonicElapsedSince(startTick: Milliseconds): Milliseconds
}

internal class SystemTimeProvider : TimeProvider {
    override fun currentTimeMillis() = System.currentTimeMillis()

    override fun currentTimestamp() = System.currentTimeMillis().toTimestamp()

    override fun elapsedSince(startTimeMillis: Timestamp): Milliseconds = Milliseconds(currentTimeMillis() - startTimeMillis.ms)

    override fun monotonicMillis(): Milliseconds = Milliseconds(SystemClock.elapsedRealtime())

    override fun monotonicElapsedSince(startTick: Milliseconds): Milliseconds =
        Milliseconds(monotonicMillis().interval - startTick.interval)
}
