package io.maestra.mobile_sdk.managers

import android.content.Context
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.models.Configuration
import io.maestra.mobile_sdk.models.Event
import io.maestra.mobile_sdk.models.Milliseconds
import io.maestra.mobile_sdk.models.toTimestamp
import io.maestra.mobile_sdk.models.withMaskedTrackingIds
import io.maestra.mobile_sdk.repository.MaestraDatabase
import io.maestra.mobile_sdk.services.BackgroundWorkManager
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

internal object DbManager {

    const val DATABASE_NAME = "maestra_db"
    const val EVENTS_TABLE_NAME = "maestra_events_table"
    const val CONFIGURATION_TABLE_NAME = "maestra_configuration_table"

    private const val MAX_EVENT_LIST_SIZE = 10000
    private const val HALF_YEAR_IN_MILLISECONDS: Long = 15552000000L
    private val DELAY_FOR_SEND_IN_BACKGROUND = Milliseconds(120_000L)

    @Volatile
    private lateinit var maestraDb: MaestraDatabase

    fun init(context: Context) = LoggingExceptionHandler.runCatching {
        if (!this::maestraDb.isInitialized) {
            maestraDb = MaestraDatabase.getInstance(context)
        }
    }

    fun addEventToQueue(context: Context, event: Event) = LoggingExceptionHandler.runCatching {
        try {
            maestraDb.eventsDao().insert(event)
            MaestraLoggerImpl.d(this, "Event ${event.eventType.operation} was added to queue")
        } catch (exception: RuntimeException) {
            MaestraLoggerImpl.e(
                this,
                "Error writing object to the database: ${event.body?.withMaskedTrackingIds()}",
                exception,
            )
        }

        BackgroundWorkManager.startOneTimeService(context)
    }

    fun getFilteredEvents(): List<Event> = LoggingExceptionHandler.runCatching(
        defaultValue = listOf(),
    ) {
        val events = getEvents().sortedBy(Event::enqueueTimestamp)
        val resultEvents = filterEvents(events)

        if (events.size > resultEvents.size) {
            CoroutineScope(Dispatchers.IO).launch { removeEventsFromQueue(events - resultEvents) }
        }

        resultEvents
    }

    fun getFilteredEventsForBackgroundSend(): List<Event> {
        val events = getFilteredEvents()
        val now = System.currentTimeMillis().toTimestamp()
        return events.filterNot { event ->
            now.ms - event.enqueueTimestamp in 0..DELAY_FOR_SEND_IN_BACKGROUND.interval
        }
    }

    fun removeEventFromQueue(event: Event) = LoggingExceptionHandler.runCatching {
        try {
            synchronized(this) { maestraDb.eventsDao().delete(event.transactionId) }
            MaestraLoggerImpl.d(
                this,
                "Event ${event.eventType.operation};${event.transactionId} was deleted from queue",
            )
        } catch (exception: RuntimeException) {
            MaestraLoggerImpl.e(this, "Error deleting item from database", exception)
        }
    }

    private fun removeEventsFromQueue(events: List<Event>) = LoggingExceptionHandler.runCatching {
        try {
            synchronized(this) { maestraDb.eventsDao().deleteEvents(events) }
            MaestraLoggerImpl.d(this, "${events.size} events were deleted from queue")
        } catch (exception: RuntimeException) {
            MaestraLoggerImpl.e(this, "Error deleting items from database", exception)
        }
    }

    fun saveConfigurations(configuration: Configuration) = LoggingExceptionHandler.runCatching {
        try {
            maestraDb.configurationDao().insert(configuration)
        } catch (exception: RuntimeException) {
            MaestraLoggerImpl.e(
                this,
                "Error writing object configuration to the database",
                exception,
            )
        }
    }

    fun getConfigurations(): Configuration? = LoggingExceptionHandler.runCatching(
        defaultValue = null,
    ) {
        try {
            maestraDb.configurationDao().get()
        } catch (exception: RuntimeException) {
            // invalid data in case of exception
            MaestraLoggerImpl.e(this, "Error reading from database", exception)
            null
        }
    }

    fun listenConfigurations(): Flow<Configuration> {
        return try {
            maestraDb.configurationDao().listenConfiguration()
        } catch (e: RuntimeException) {
            MaestraLoggerImpl.e(this, "Error reading from database", e)
            flowOf(null)
        }.filterNotNull()
    }

    private fun getEvents(): List<Event> = LoggingExceptionHandler.runCatching(
        defaultValue = listOf(),
    ) {
        synchronized(this) { maestraDb.eventsDao().getAll() }
    }

    fun removeAllEventsFromQueue() {
        try {
            maestraDb.eventsDao().deleteAll()
        } catch (exception: RuntimeException) {
            // invalid data in case of exception
            MaestraLoggerImpl.e(this, "Error reading from database", exception)
        }
    }

    private fun filterEvents(events: List<Event>): List<Event> {
        val time = System.currentTimeMillis()
        val filteredEvents = events.filterNot { it.isTooOld(time) }

        return filteredEvents.takeLast(MAX_EVENT_LIST_SIZE)
    }

    private fun Event.isTooOld(
        timeNow: Long,
    ): Boolean = LoggingExceptionHandler.runCatching(defaultValue = false) {
        timeNow - this.enqueueTimestamp >= HALF_YEAR_IN_MILLISECONDS
    }
}
