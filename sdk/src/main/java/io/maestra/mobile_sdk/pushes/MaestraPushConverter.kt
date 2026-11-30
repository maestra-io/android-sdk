package io.maestra.mobile_sdk.pushes

import io.maestra.mobile_sdk.logger.maestraLogI
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/**
 * An interface for internal sdk work only. Do not implement it
 * */
public abstract class MaestraPushConverter<in RemoteMessage> {

    private val gson by lazy { Gson() }

    /**
     * Gets push data [RemoteMessage.data] as [Map]
     **/
    protected abstract fun RemoteMessage.pushData(): Map<String, String>

    /**
     * Checks if [RemoteMessage] is sent with Maestra
     * Returns true if it is or false otherwise
     **/
    public fun isMaestraPush(remoteMessage: RemoteMessage): Boolean {
        return isMaestraPush(remoteMessage.pushData())
    }

    /**
     * Checks if [RemoteMessage.data] is sent with Maestra
     * Returns true if it is or false otherwise
     **/
    public fun isMaestraPush(data: Map<String, String>): Boolean {
        return runCatching { convertToMaestraRemoteMessage(data) }.getOrNull() != null
    }

    /**
     * Converts [RemoteMessage] to [MaestraRemoteMessage]
     * Use this method to get Maestra push-notification data
     * It is encouraged to use this method inside try/catch block
     * @throws JsonSyntaxException – if remote message can't be parsed
     **/
    public fun convertToMaestraRemoteMessage(remoteMessage: RemoteMessage?): MaestraRemoteMessage? {
        return remoteMessage?.pushData()?.let { convertToMaestraRemoteMessage(it) }
    }

    /**
     * Converts [RemoteMessage.data] to [MaestraRemoteMessage]
     * Use this method to get Maestra push-notification data
     * It is encouraged to use this method inside try/catch block
     * @throws JsonSyntaxException – if remote message can't be parsed
     **/
    public fun convertToMaestraRemoteMessage(data: Map<String, String>): MaestraRemoteMessage? {
        val uniqueKey = data[MaestraRemoteMessage.DATA_UNIQUE_KEY]
        if (uniqueKey.isNullOrEmpty()) {
            maestraLogI("Unique key is empty")
            return null
        }
        val pushActionsType = object : TypeToken<List<PushAction>>() {}.type
        return MaestraRemoteMessage(
            uniqueKey = uniqueKey,
            title = data[MaestraRemoteMessage.DATA_TITLE] ?: "",
            description = data[MaestraRemoteMessage.DATA_MESSAGE] ?: "",
            pushActions = runCatching {
                gson.fromJson<List<PushAction>>(
                    data[MaestraRemoteMessage.DATA_BUTTONS],
                    pushActionsType
                ) ?: emptyList()
            }.getOrDefault(
                emptyList()
            ),
            pushLink = data[MaestraRemoteMessage.DATA_PUSH_CLICK_URL],
            imageUrl = data[MaestraRemoteMessage.DATA_IMAGE_URL],
            payload = data[MaestraRemoteMessage.DATA_PAYLOAD],
        )
    }
}
