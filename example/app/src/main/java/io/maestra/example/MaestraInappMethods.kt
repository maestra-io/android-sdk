package io.maestra.example

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.inapp.presentation.callbacks.EmptyInAppCallback

fun chooseInappCallback(selectedInappCallback: RegisterInappCallback) {
    when (selectedInappCallback) {
        //by default apply ComposableInAppCallback
        RegisterInappCallback.DEFAULT -> {}
        RegisterInappCallback.CUSTOM ->
            Maestra.registerInAppCallback(CustomInAppCallback)

        RegisterInappCallback.CHOOSE_MAESTRA_CALLBACK -> Maestra.registerInAppCallback(
            EmptyInAppCallback()
        )
    }
}


