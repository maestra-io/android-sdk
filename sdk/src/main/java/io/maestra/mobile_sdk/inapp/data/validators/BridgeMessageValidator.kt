package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.annotations.InternalMaestraApi
import io.maestra.mobile_sdk.inapp.presentation.view.BridgeMessage
import io.maestra.mobile_sdk.logger.maestraLogW

@OptIn(InternalMaestraApi::class)
internal class BridgeMessageValidator : Validator<BridgeMessage?> {
    override fun isValid(item: BridgeMessage?): Boolean {
        item ?: return false

        runCatching {
            if (item.id.isBlank()) {
                maestraLogW("BridgeMessage id is empty")
                return false
            }

            if (item.type !in listOf(
                    BridgeMessage.TYPE_REQUEST,
                    BridgeMessage.TYPE_RESPONSE,
                    BridgeMessage.TYPE_ERROR
                )
            ) {
                maestraLogW("BridgeMessage type ${item.type} is not supported")
                return false
            }

            if (item.action.name.isEmpty()) {
                maestraLogW("BridgeMessage action is empty")
                return false
            }

            if (item.timestamp <= 0L) {
                maestraLogW("BridgeMessage timestamp must be positive")
                return false
            }

            if (item.version < BridgeMessage.VERSION) {
                maestraLogW("BridgeMessage version ${item.version} is not supported, expected >= ${BridgeMessage.VERSION}")
                return false
            }
        }.onFailure { error ->
            maestraLogW("BridgeMessage validation error: $error")
            return false
        }

        return true
    }
}
