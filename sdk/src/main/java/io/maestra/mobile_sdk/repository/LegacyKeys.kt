package io.maestra.mobile_sdk.repository

/**
 * On-device storage names written by SDK versions released before the rename.
 * Only the one-time migrations in [LegacyStorageMigration] and the Room migrations that run on the
 * old schema may use them; never write new data under these names.
 */
internal object LegacyKeys {

    const val DATABASE_NAME: String = "mindbox_db"
    const val EVENTS_TABLE_NAME: String = "mindbox_events_table"
    const val CONFIGURATION_TABLE_NAME: String = "mindbox_configuration_table"

    const val WEBVIEW_LOCAL_STATE_FILE_NAME: String = "mindbox_webview_local_state"

    const val BACKGROUND_WORK_TAG_PREFIX: String = "MindboxBackgroundWorkManager-"
    const val NOTIFICATION_WORK_TAG_PREFIX: String = "MindboxNotificationWorkManager-"
}
