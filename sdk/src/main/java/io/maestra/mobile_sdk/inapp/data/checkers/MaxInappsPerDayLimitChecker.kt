package io.maestra.mobile_sdk.inapp.data.checkers

import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.checkers.Checker
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.InAppRepository
import io.maestra.mobile_sdk.inapp.domain.models.ShowReservation
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.Timestamp
import io.maestra.mobile_sdk.utils.TimeProvider
import io.maestra.mobile_sdk.utils.getDayStartTimestamp
import java.util.concurrent.TimeUnit

internal class MaxInappsPerDayLimitChecker(
    private val inAppRepository: InAppRepository,
    private val sessionStorageManager: SessionStorageManager,
    private val timeProvider: TimeProvider
) : Checker {

    override fun check(reservations: Collection<ShowReservation>): Boolean {
        return when (val maxInappsPerDayCount = sessionStorageManager.state.inAppShowLimitsSettings.maxInappsPerDay) {
            null -> {
                maestraLogI("[ShowBudget] [Daily] No limit specified")
                true
            }

            else -> {
                val startOfDay: Timestamp = getDayStartTimestamp(timeProvider.currentTimestamp())
                val shownInAppsToday = inAppRepository.getShownInApps()
                    .values
                    .flatten()
                    .count { timestamp ->
                        timestamp in startOfDay.ms until startOfDay.ms + TimeUnit.DAYS.toMillis(1)
                    }
                val isAllowed = maxInappsPerDayCount > shownInAppsToday + reservations.size
                maestraLogI(
                    "[ShowBudget] [Daily] counted today: $shownInAppsToday, reserved: ${reservations.size}, limit: $maxInappsPerDayCount, allowed: $isAllowed"
                )
                isAllowed
            }
        }
    }
}
