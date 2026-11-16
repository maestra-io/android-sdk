package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.inapp.data.dto.BackgroundDto
import io.maestra.mobile_sdk.logger.maestraLogW

internal class WebViewLayerValidator : Validator<BackgroundDto.LayerDto.WebViewLayerDto?> {

    override fun isValid(item: BackgroundDto.LayerDto.WebViewLayerDto?): Boolean {
        if (item == null) {
            maestraLogW("InApp is invalid. WebView layer is null")
            return false
        }
        if (item.type != BackgroundDto.LayerDto.WebViewLayerDto.WEBVIEW_TYPE_JSON_NAME) {
            maestraLogW(
                "InApp is invalid. WebView layer is expected to have type = ${BackgroundDto.LayerDto.WebViewLayerDto.WEBVIEW_TYPE_JSON_NAME}. " +
                    "Actual type = ${item.type}"
            )
            return false
        }
        if (item.baseUrl.isNullOrBlank()) {
            maestraLogW(
                "InApp is invalid. WebView layer is expected to have non-blank baseUrl. " +
                    "Actual baseUrl = ${item.baseUrl}"
            )
            return false
        }
        if (item.contentUrl.isNullOrBlank()) {
            maestraLogW(
                "InApp is invalid. WebView layer is expected to have non-blank contentUrl. " +
                    "Actual contentUrl = ${item.contentUrl}"
            )
            return false
        }
        return true
    }
}
