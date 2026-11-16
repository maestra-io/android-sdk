package io.maestra.mobile_sdk.inapp.domain.interfaces.repositories

import io.maestra.mobile_sdk.inapp.domain.models.CustomerSegmentationFetchStatus
import io.maestra.mobile_sdk.inapp.domain.models.CustomerSegmentationInApp
import io.maestra.mobile_sdk.inapp.domain.models.ProductSegmentationFetchStatus
import io.maestra.mobile_sdk.inapp.domain.models.ProductSegmentationResponseWrapper

internal interface InAppSegmentationRepository {

    suspend fun fetchCustomerSegmentations()

    suspend fun fetchProductSegmentation(product: Pair<String, String>)

    fun getProductSegmentations(productId: Pair<String, String>): Set<ProductSegmentationResponseWrapper?>

    fun setCustomerSegmentationStatus(status: CustomerSegmentationFetchStatus)

    fun getCustomerSegmentationFetched(): CustomerSegmentationFetchStatus

    fun getProductSegmentationFetched(productId: Pair<String, String>): ProductSegmentationFetchStatus

    fun getCustomerSegmentations(): List<CustomerSegmentationInApp>
}
