package io.maestra.mobile_sdk.inapp.presentation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import io.maestra.mobile_sdk.inapp.presentation.actions.PushActivationActivity
import io.maestra.mobile_sdk.logger.maestraLogE
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.managers.RequestPermissionManager
import io.maestra.mobile_sdk.utils.Constants
import io.maestra.mobile_sdk.utils.loggingRunCatching

internal class MaestraNotificationManagerImpl(
    private val context: Context,
    private val requestPermissionManager: RequestPermissionManager
) : MaestraNotificationManager {

    override var shouldOpenSettings: Boolean = true

    override fun isNotificationEnabled(): Boolean {
        return runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrElse { _ ->
            maestraLogE("Unknown error checking notification permission status")
            true
        }
    }

    override fun openNotificationSettings(activity: Activity, channelId: String?) {
        loggingRunCatching {
            val intent = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
                        putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
                    }
                }
                else -> {
                    Intent(Constants.NOTIFICATION_SETTINGS).apply {
                        putExtra(Constants.APP_PACKAGE_NAME, activity.packageName)
                        putExtra(Constants.APP_UID_NAME, activity.applicationInfo.uid)
                    }
                }
            }
            maestraLogI("Opening notification settings")
            activity.startActivity(intent)
        }
    }

    override fun openApplicationSettings(activity: Activity) {
        loggingRunCatching {
            val packageUri: Uri = Uri.fromParts("package", activity.packageName, null)
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
            maestraLogI("Opening application settings")
            activity.startActivity(intent)
        }
    }

    override fun requestPermission(activity: Activity) {
        loggingRunCatching {
            if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                maestraLogI("Notification is enabled now, don't try request permission")
                return@loggingRunCatching
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requestPermissionManager.increaseRequestCounter()
                if (activity.shouldShowRequestPermissionRationale(Constants.POST_NOTIFICATION)) {
                    shouldOpenSettings = false
                }

                val intent = Intent(activity, PushActivationActivity::class.java)
                activity.startActivity(intent)
            } else {
                openNotificationSettings(activity)
            }
        }
    }
}
