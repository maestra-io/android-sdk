package io.maestra.mobile_sdk.models

import io.maestra.mobile_sdk.inapp.domain.models.ProductRequestDto
import io.maestra.mobile_sdk.inapp.domain.models.ProductSegmentationRequestDto
import io.maestra.mobile_sdk.inapp.domain.models.SegmentationRequestDto
import io.maestra.mobile_sdk.inapp.domain.models.SegmentationRequestIds
import io.maestra.mobile_sdk.models.operation.Ids

internal class ProductSegmentationRequestStub {

    companion object {

        fun getProductSegmentationRequestDto() = ProductSegmentationRequestDto(
            products = emptyList(),
            segmentations = emptyList()
        )

        fun getProductRequestDto() = ProductRequestDto(
            ids = Ids("" to "")
        )

        fun getSegmentationRequestDto() = SegmentationRequestDto(
            ids = SegmentationRequestIds("")
        )
    }
}
