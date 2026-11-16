package io.maestra.maestra_firebase_starter

import io.maestra.maestra_firebase.MaestraFirebase
import io.maestra.maestra_sdk_starter_core.MaestraCoreStarter
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

public class MaestraStarterFirebaseService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        MaestraCoreStarter.onNewToken(applicationContext, token, MaestraFirebase)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        MaestraCoreStarter.onMessageReceived(application, remoteMessage)
    }
}
