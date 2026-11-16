package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.equalsAny
import io.maestra.mobile_sdk.logger.maestraLogW
import io.maestra.mobile_sdk.models.operation.response.ABTestDto

internal class VariantValidator : Validator<ABTestDto.VariantDto?> {

    override fun isValid(item: ABTestDto.VariantDto?): Boolean {
        if (item == null) {
            maestraLogW("Variant item can not be null")
            return false
        }

        if (item.id.isBlank()) {
            maestraLogW("The 'id' field can not be null or empty")
            return false
        }

        if (item.modulus == null) {
            maestraLogW("The 'modulus' field can not be null")
            return false
        }

        if (item.modulus.lower == null ||
            item.modulus.upper == null ||
            item.modulus.lower < 0 ||
            item.modulus.upper > 100 ||
            item.modulus.lower >= item.modulus.upper
        ) {
            maestraLogW("The 'lower' and 'upper' field is invalid")
            return false
        }

        if (item.objects == null) {
            maestraLogW("The 'objects' field can not be null")
            return false
        }

        if (item.objects.size != 1) {
            maestraLogW("The 'objects' field must be only one")
            return false
        }

        if (!item.objects.first().type.equals(TYPE_IN_APPS)) {
            maestraLogW("The 'objects' field type can be $TYPE_IN_APPS")
            return false
        }

        if (!item.objects.first().kind.equalsAny(ALL, CONCRETE)) {
            maestraLogW("The 'kind' field must be $ALL or $CONCRETE")
            return false
        }

        return true
    }

    companion object {
        private const val TYPE_IN_APPS = "inapps"
        private const val ALL = "all"
        private const val CONCRETE = "concrete"
    }
}
