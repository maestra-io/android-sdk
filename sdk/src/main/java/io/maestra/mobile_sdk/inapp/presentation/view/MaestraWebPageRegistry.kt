package io.maestra.mobile_sdk.inapp.presentation.view

import io.maestra.mobile_sdk.logger.maestraLogI
import java.lang.ref.WeakReference

internal fun interface MaestraWebPage {
    fun push(action: WebViewAction, payload: String)
}

internal class MaestraWebPageRegistry {

    private val pages = mutableListOf<WeakReference<MaestraWebPage>>()

    fun register(page: MaestraWebPage) {
        val count = synchronized(pages) {
            sweep()
            if (pages.any { reference -> reference.get() === page }) return
            pages.add(WeakReference(page))
            pages.size
        }
        maestraLogI("[WebView] Registry: page registered, $count live")
    }

    fun unregister(page: MaestraWebPage) {
        val count = synchronized(pages) {
            sweep()
            if (!pages.removeAll { reference -> reference.get() === page }) return
            pages.size
        }
        maestraLogI("[WebView] Registry: page released, $count live")
    }

    fun broadcast(action: WebViewAction, payload: String, excludingAuthor: MaestraWebPage?) {
        val receivers = synchronized(pages) {
            sweep()
            pages.mapNotNull { reference -> reference.get() }
                .filter { page -> page !== excludingAuthor }
        }
        if (receivers.isEmpty()) {
            maestraLogI("[WebView] Registry: nobody to receive '$action'")
            return
        }
        maestraLogI("[WebView] Registry: broadcasting '$action' to ${receivers.size} page(s)")
        receivers.forEach { page -> page.push(action, payload) }
    }

    private fun sweep() {
        pages.removeAll { reference -> reference.get() == null }
    }
}
