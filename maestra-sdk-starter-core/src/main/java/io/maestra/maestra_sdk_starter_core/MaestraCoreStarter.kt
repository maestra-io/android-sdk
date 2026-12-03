package io.maestra.maestra_sdk_starter_core

import android.app.Activity
import android.app.Application
import android.content.Context
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.logger.Level
import io.maestra.mobile_sdk.pushes.MaestraPushService

/**
 * A object for internal sdk work only. Do not use it
 * */
public object MaestraCoreStarter {

    private fun getNotificationData(application: Application): MaestraNotificationConfig =
        application.applicationContext.let { context ->
            MaestraNotificationConfig(
                channelId = context.getDefaultChannelId(),
                channelName = context.getDefaultChannelName(),
                channelDescription = context.getDefaultChannelDescription(),
                smallIcon = getDefaultSmallIcon(),
                defaultActivity = getLauncherActivity(application)
            )
        }

    /**
     * A method for internal sdk work only. Do not use it
     * */
    public fun onMessageReceived(application: Application, remoteMessage: Any?) {
        val notificationConfig = runCatching { getNotificationData(application) }.getOrElse { exception ->
            Maestra.writeLog(exception.message.toString(), Level.ERROR)
            return
        }
        notificationConfig.defaultActivity?.let { defaultActivity ->
            Maestra.handleRemoteMessage(
                context = application.applicationContext,
                activities = notificationConfig.activities,
                message = remoteMessage,
                channelId = notificationConfig.channelId,
                channelName = notificationConfig.channelName,
                pushSmallIcon = notificationConfig.smallIcon,
                defaultActivity = defaultActivity,
                channelDescription = notificationConfig.channelDescription
            )
        } ?: Maestra.writeLog("defaultActivity is null when try show notification in core starter", Level.ERROR)
    }

    /**
     * A method for internal sdk work only. Do not use it
     * */
    public fun onNewToken(context: Context, token: String, provider: MaestraPushService) {
        Maestra.updatePushToken(context, token, provider)
    }

    private fun getLauncherActivity(application: Application): Class<out Activity>? {
        val packageManager = application.packageManager
        return packageManager.getLaunchIntentForPackage(application.packageName)
            ?.component
            ?.let { launcher ->
                runCatching { packageManager.getActivityInfo(launcher, 0).targetActivity }.getOrNull()
                    ?: launcher.className
            }
            ?.let { className ->
                // The app's launcher Activity comes from the merged manifest, which AGP keeps by name.
                @Suppress("UnjustifiedReflection")
                Class.forName(className).asSubclass(Activity::class.java)
            }
    }

    private fun Context.getDefaultChannelId(): String = getString(R.string.maestra_default_channel_id)

    private fun Context.getDefaultChannelName(): String = getString(R.string.maestra_default_channel_name)

    private fun Context.getDefaultChannelDescription(): String = getString(R.string.maestra_default_channel_description)

    private fun getDefaultSmallIcon(): Int = R.drawable.maestra_notification_small_icon
}
