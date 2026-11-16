package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.inapp.data.dto.BackgroundDto
import io.maestra.mobile_sdk.inapp.data.dto.PayloadDto
import io.maestra.mobile_sdk.logger.maestraLogI

internal class SnackbarValidator(
    private val imageLayerValidator: ImageLayerValidator,
    private val elementValidator: SnackBarElementValidator
) : Validator<PayloadDto.SnackbarDto?> {
    override fun isValid(item: PayloadDto.SnackbarDto?): Boolean {
        if (item?.type != PayloadDto.SnackbarDto.SNACKBAR_JSON_NAME) {
            maestraLogI("InApp is not valid. Expected type is ${PayloadDto.SnackbarDto.SNACKBAR_JSON_NAME}. Actual type = ${item?.type}")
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
                else -> {
                    maestraLogI("InApp is not valid. Snackbar supports only image layer, got ${layerDto.javaClass.simpleName}")
                    true
                }
            }
        }
        if (invalidLayer != null) {
            maestraLogI("InApp is not valid. At least one layer is invalid")
            return false
        }
        val isValidMargin = item.content.position.margin.isValidPosition()
        if (!isValidMargin) {
            maestraLogI("InApp has invalid margin")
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
