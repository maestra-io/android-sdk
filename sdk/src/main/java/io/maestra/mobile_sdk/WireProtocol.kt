package io.maestra.mobile_sdk

/**
 * JSON names and values the backend sends or reads. They are part of the API contract and must
 * not change with the SDK branding.
 */
internal object WireProtocol {

    /** Key of the customer id inside `ids` objects. */
    const val IDS_CUSTOMER_ID_KEY: String = "customerId"

    /**
     * `type` value of a promotion created in the platform (as opposed to `external`). The backend
     * renamed it from the former brand name; the SDK reads only the new value.
     */
    const val PROMOTION_TYPE_INTERNAL: String = "internal"
}
