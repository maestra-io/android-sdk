package io.maestra.mobile_sdk.utils

import io.maestra.mobile_sdk.inapp.domain.interfaces.checkers.Checker
import io.maestra.mobile_sdk.inapp.domain.models.ShowReservation

internal fun allAllow(reservations: Collection<ShowReservation>, vararg checkers: Checker): Boolean =
    loggingRunCatching(defaultValue = true) {
        checkers.all { it.check(reservations) }
    }
