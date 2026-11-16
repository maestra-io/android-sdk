package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.inapp.data.dto.ElementDto
import io.maestra.mobile_sdk.isInRange
import io.maestra.mobile_sdk.logger.maestraLogI

internal class CloseButtonSnackbarSizeValidator : Validator<ElementDto.CloseButtonElementDto.SizeDto?> {
    override fun isValid(item: ElementDto.CloseButtonElementDto.SizeDto?): Boolean {
        val rez = item?.kind != null &&
            item.height.isInRange(0.0, Double.MAX_VALUE) &&
            item.width.isInRange(0.0, Double.MAX_VALUE)
        if (!rez) {
            maestraLogI(
                "Close button size is not valid. Expected kind != null and width/height in range [0, inf]. " +
                    "Actual params : kind =  ${item?.kind}, height = ${item?.height}, width = ${item?.width}"
            )
        }
        return rez
    }
}
