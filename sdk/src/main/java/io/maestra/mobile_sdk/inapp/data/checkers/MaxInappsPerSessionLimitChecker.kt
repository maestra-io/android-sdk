package io.maestra.mobile_sdk.inapp.data.checkers

import io.maestra.mobile_sdk.inapp.data.managers.SessionStorageManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.checkers.Checker
import io.maestra.mobile_sdk.inapp.domain.models.ShowReservation
import io.maestra.mobile_sdk.logger.maestraLogI

internal class MaxInappsPerSessionLimitChecker(
    private val sessionStorageManager: SessionStorageManager
) : Checker {

    override fun check(reservations: Collection<ShowReservation>): Boolean {
        return when (val maxInappsPerSessionCount = sessionStorageManager.state.inAppShowLimitsSettings.maxInappsPerSession) {
            null -> {
                maestraLogI("[ShowBudget] [Session] No limit specified")
                true
            }

            else -> {
                val shownInSession = sessionStorageManager.state.inAppMessageShownInSession.size
                val isAllowed = maxInappsPerSessionCount > shownInSession + reservations.size
                maestraLogI(
                    "[ShowBudget] [Session] counted: $shownInSession, reserved: ${reservations.size}, limit: $maxInappsPerSessionCount, allowed: $isAllowed"
                )
                isAllowed
            }
        }
    }
}
