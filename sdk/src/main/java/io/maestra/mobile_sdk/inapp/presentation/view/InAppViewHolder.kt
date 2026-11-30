package io.maestra.mobile_sdk.inapp.presentation.view

import io.maestra.mobile_sdk.inapp.domain.models.InAppType
import io.maestra.mobile_sdk.inapp.domain.models.InAppTypeWrapper
import io.maestra.mobile_sdk.inapp.presentation.InAppCallback
import io.maestra.mobile_sdk.inapp.presentation.MaestraView

internal interface InAppViewHolder<T : InAppType> {

    val wrapper: InAppTypeWrapper<T>

    val inAppController: InAppController

    val inAppCallback: InAppCallback

    val isActive: Boolean

    fun show(currentRoot: MaestraView)

    fun reattach(currentRoot: MaestraView) {
        show(currentRoot)
    }

    fun canReuseOnRestore(inAppId: String): Boolean = false

    fun onClose()

    fun onStop()

    fun interface InAppController {

        fun close()
    }
}
