package io.maestra.mobile_sdk.inapp.data.managers

import io.maestra.mobile_sdk.countsShows
import io.maestra.mobile_sdk.inapp.domain.interfaces.checkers.Checker
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.ShowBudgetManager
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.ShowBudgetOwner
import io.maestra.mobile_sdk.inapp.domain.interfaces.managers.ShowReservationOutcome
import io.maestra.mobile_sdk.inapp.domain.interfaces.repositories.InAppRepository
import io.maestra.mobile_sdk.inapp.domain.models.Frequency
import io.maestra.mobile_sdk.inapp.domain.models.ShowReservation
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.Timestamp
import io.maestra.mobile_sdk.utils.TimeProvider
import io.maestra.mobile_sdk.utils.allAllow

internal class ShowBudgetManagerImpl(
    private val sessionStorageManager: SessionStorageManager,
    private val inAppRepository: InAppRepository,
    private val timeProvider: TimeProvider,
    private val maxInappsPerSessionLimitChecker: Checker,
    private val maxInappsPerDayLimitChecker: Checker,
    private val minIntervalBetweenShowsLimitChecker: Checker,
) : ShowBudgetManager {

    private val lock: Any get() = sessionStorageManager.showBudgetLock

    override fun holds(owner: ShowBudgetOwner, inAppId: String): Boolean =
        synchronized(lock) { sessionStorageManager.state.showReservations[owner]?.inAppId == inAppId }

    override fun reserve(
        owner: ShowBudgetOwner,
        inAppId: String,
        frequency: Frequency,
        isPriority: Boolean
    ): ShowReservationOutcome {
        synchronized(lock) {
            if (holds(owner, inAppId)) {
                maestraLogI("$owner already holds a show reservation for in-app $inAppId")
                return ShowReservationOutcome.ALREADY_HELD
            }
            val reservations = sessionStorageManager.state.showReservations
            val held = reservations[owner]
            if (held != null) {
                maestraLogI("$owner drops its reservation for in-app ${held.inAppId}: a newer candidate replaces it")
                reservations.remove(owner)
            }
            if (bypassesBudgets(frequency, isPriority)) {
                maestraLogI("[ShowBudget] In-app $inAppId ${if (isPriority) "is priority" else "has unlimited frequency"}, limits not checked")
                return ShowReservationOutcome.NOT_NEEDED
            }
            if (!budgetsAllow(reservations.values)) {
                maestraLogI("[ShowBudget] In-app $inAppId refused by show limits")
                return ShowReservationOutcome.REFUSED
            }
            reservations[owner] = ShowReservation(inAppId, timeProvider.currentTimestamp())
            maestraLogI("$owner reserved a show for in-app $inAppId (${reservations.size} reservation(s) held)")
            return ShowReservationOutcome.GRANTED
        }
    }

    override fun commit(
        owner: ShowBudgetOwner,
        inAppId: String,
        frequency: Frequency,
        shownAt: Timestamp
    ) {
        synchronized(lock) {
            val held = sessionStorageManager.state.showReservations[owner]
            if (held != null && held.inAppId != inAppId) {
                maestraLogI("$owner now holds a reservation for in-app ${held.inAppId}, the show of $inAppId leaves it in place")
            } else {
                sessionStorageManager.state.showReservations.remove(owner)
            }
            if (!frequency.countsShows()) {
                maestraLogI("[ShowBudget] In-app $inAppId has unlimited frequency, show not counted")
                return
            }
            maestraLogI("Counting a show of in-app $inAppId (frequency ${frequency.delay})")
            inAppRepository.setInAppShown(inAppId)
            inAppRepository.saveShownInApp(inAppId, shownAt.ms)
            inAppRepository.saveInAppStateChangeTime(shownAt)
        }
    }

    override fun release(owner: ShowBudgetOwner) {
        synchronized(lock) {
            val released = sessionStorageManager.state.showReservations.remove(owner) ?: return
            maestraLogI("$owner released its show reservation for in-app ${released.inAppId}")
        }
    }

    override fun recordCooldown(frequency: Frequency, at: Timestamp) {
        if (!frequency.countsShows()) return
        synchronized(lock) { inAppRepository.saveInAppStateChangeTime(at) }
    }

    private fun bypassesBudgets(frequency: Frequency, isPriority: Boolean): Boolean =
        isPriority || !frequency.countsShows()

    private fun budgetsAllow(reservations: Collection<ShowReservation>): Boolean =
        allAllow(
            reservations,
            maxInappsPerSessionLimitChecker,
            maxInappsPerDayLimitChecker,
            minIntervalBetweenShowsLimitChecker
        )
}
