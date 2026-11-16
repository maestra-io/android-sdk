package io.maestra.example

import android.util.Log
import io.maestra.mobile_sdk.Maestra
import io.maestra.maestra_firebase.MaestraFirebase
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MaestraFirebaseMessagingService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {

        val channelId = "maestra_app_channel"
        val channelName = "defaultChannelName"
        val channelDescription = "defaultDescription"
        val pushSmallIcon = R.mipmap.ic_launcher

        super.onMessageReceived(message)
        // Listing of links and activities that should be opened by different links
        val activities = mapOf(
            SECOND_ACTIVITY_PUSH_URL to ActivityTransitionByPush::class.java
        )
        // Default Active. It will open if a link that is not in the list is received
        val defaultActivity = MainActivity::class.java

        // Method for rendering mobile push from Maestra
        // Override resource maestra_default_notification_color to change color pushSmallIcon
        val messageWasHandled = Maestra.handleRemoteMessage(
            context = applicationContext,
            message = message,
            activities = activities,
            channelId = channelId,
            channelName = channelName,
            pushSmallIcon = pushSmallIcon,
            defaultActivity = defaultActivity,
            channelDescription = channelDescription
        )

        // Method for checking if push is from Maestra
        val isMaestraPush = MaestraFirebase.isMaestraPush(remoteMessage = message)

        // Method for getting info from Maestra push
        val maestraMessage = MaestraFirebase.convertToMaestraRemoteMessage(remoteMessage = message)
        Log.d(Utils.TAG, maestraMessage.toString())
        // If you want to save the notification you can call your save function from here.
        maestraMessage?.let {
            NotificationStorage.addNotification(it)
        }
        if (!messageWasHandled) {
            // If the push notification was not from Maestra or it contains incorrect data, you can write a fallback to process it.
            Log.d(Utils.TAG, "This push not from Maestra")
        }
    }

    override fun onNewToken(token: String) {
        // Token transfer to Maestra SDK
        //https://developers.maestra.io/docs/android-sdk-methods#updatepushtoken
        Maestra.updatePushToken(
            context = applicationContext,
            token = token,
            pushService = MaestraFirebase
        )
    }
}