package io.maestra.mobile_sdk.inapp.domain.models

import io.maestra.mobile_sdk.di.maestraInject
import io.maestra.mobile_sdk.models.operation.request.OperationBodyRequest

internal data class ViewProductCategoryNode(
    override val type: String,
    val kind: KindSubstring,
    val value: String,
) : OperationNodeBase(type) {

    private val mobileConfigRepository by maestraInject { mobileConfigRepository }
    private val gson by maestraInject { gson }

    override fun checkTargeting(data: TargetingData): Boolean {
        if (data !is TargetingData.OperationBody) return false
        val body = data.operationBody?.let { operationBody ->
            gson.fromJson(operationBody, OperationBodyRequest::class.java)
        } ?: return false

        val externalIds = body.viewProductCategory?.productCategory?.ids?.ids?.values
            ?.filterNotNull() ?: return false

        return when (kind) {
            KindSubstring.SUBSTRING -> externalIds.any { externalId ->
                externalId.contains(value, ignoreCase = true)
            }
            KindSubstring.NOT_SUBSTRING -> externalIds.any { externalId ->
                !externalId.contains(value, ignoreCase = true)
            }
            KindSubstring.STARTS_WITH -> externalIds.any { externalId ->
                externalId.startsWith(value, ignoreCase = true)
            }
            KindSubstring.ENDS_WITH -> externalIds.any { externalId ->
                externalId.endsWith(value, ignoreCase = true)
            }
        }
    }

    override suspend fun getOperationsSet(): Set<String> =
        mobileConfigRepository.getOperations()[OperationName.VIEW_CATEGORY]?.systemName?.let {
            setOf(it)
        } ?: setOf()
}
