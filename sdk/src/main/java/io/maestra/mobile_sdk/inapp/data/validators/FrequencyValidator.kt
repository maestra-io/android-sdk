package io.maestra.mobile_sdk.inapp.data.validators

import io.maestra.mobile_sdk.equalsAny
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyOnceDto.Companion.FREQUENCY_KIND_LIFETIME
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyOnceDto.Companion.FREQUENCY_KIND_SESSION
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyPeriodicDto.Companion.FREQUENCY_UNIT_DAYS
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyPeriodicDto.Companion.FREQUENCY_UNIT_HOURS
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyPeriodicDto.Companion.FREQUENCY_UNIT_MINUTES
import io.maestra.mobile_sdk.models.operation.response.FrequencyDto.FrequencyPeriodicDto.Companion.FREQUENCY_UNIT_SECONDS

internal class FrequencyValidator : Validator<FrequencyDto> {
    override fun isValid(item: FrequencyDto): Boolean =
        when (item) {
            is FrequencyDto.FrequencyOnceDto -> {
                val isValid = (item.type == FREQUENCY_TYPE_ONCE && item.kind.equalsAny(ignoreCase = true, values = arrayOf(FREQUENCY_KIND_LIFETIME, FREQUENCY_KIND_SESSION)))
                maestraLogI("Current frequency is once and it's kind is ${item.kind}. It is valid = $isValid")
                isValid
            }

            is FrequencyDto.FrequencyPeriodicDto -> {
                val isValid = item.type == FREQUENCY_TYPE_PERIODIC && item.value > 0 && item.unit.equalsAny(ignoreCase = true,
                    values = arrayOf(FREQUENCY_UNIT_HOURS, FREQUENCY_UNIT_DAYS, FREQUENCY_UNIT_MINUTES, FREQUENCY_UNIT_SECONDS))
                maestraLogI("Current frequency is periodic, it's unit is ${item.unit} and delay is ${item.value}. It is valid = $isValid")
                isValid
            }

            is FrequencyDto.FrequencyUnlimitedDto -> {
                val isValid = item.type == FREQUENCY_TYPE_UNLIMITED
                maestraLogI("Current frequency is unlimited. It is valid = $isValid")
                isValid
            }
        }

    internal companion object {
        private const val FREQUENCY_TYPE_ONCE = "once"
        private const val FREQUENCY_TYPE_PERIODIC = "periodic"
        private const val FREQUENCY_TYPE_UNLIMITED = "unlimited"
    }
}
