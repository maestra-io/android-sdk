package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.inapp.data.dto.BackgroundDto
import io.maestra.mobile_sdk.inapp.data.dto.PayloadDto
import io.maestra.mobile_sdk.logger.maestraLogI

internal class ModalWindowValidator(
    private val imageLayerValidator: ImageLayerValidator,
    private val webViewLayerValidator: WebViewLayerValidator,
    private val elementValidator: ModalElementValidator
) : Validator<PayloadDto.ModalWindowDto?> {

    override fun isValid(item: PayloadDto.ModalWindowDto?): Boolean {
        if (item?.type != PayloadDto.ModalWindowDto.MODAL_JSON_NAME) {
            maestraLogI("InApp is not valid. Expected type = ${PayloadDto.ModalWindowDto.MODAL_JSON_NAME}, actual type = ${item?.type}")
            return false
        }
        val layers = item.content?.background?.layers?.filterNotNull()
        if (layers.isNullOrEmpty()) {
            maestraLogI("InApp is not valid. Layers should not be empty. Layers are = $layers")
            return false
        }
        val invalidLayer = layers.find { layerDto ->
            when (layerDto) {
                is BackgroundDto.LayerDto.ImageLayerDto -> {
                    maestraLogI("Start checking image layer")
                    val rez = imageLayerValidator.isValid(layerDto)
                    maestraLogI("Finish checking image layer and it's validity = $rez")
                    !rez
                }
                is BackgroundDto.LayerDto.WebViewLayerDto -> {
                    val rez = webViewLayerValidator.isValid(layerDto)
                    maestraLogI("Finish checking webview layer and it's validity = $rez")
                    !rez
                }
            }
        }
        if (invalidLayer != null) {
            maestraLogI("InApp is not valid. At least one layer is invalid")
            return false
        }
        item.content.elements?.forEach { elementDto ->
            if (!elementValidator.isValid(elementDto)) {
                maestraLogI("InApp is not valid. At least one element is invalid")
                return false
            }
        }
        maestraLogI("Current inApp payload is valid")
        return true
    }
}
