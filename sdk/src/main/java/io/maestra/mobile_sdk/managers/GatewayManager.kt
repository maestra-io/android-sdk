package io.maestra.mobile_sdk.managers

import android.util.Log
import androidx.annotation.VisibleForTesting
import io.maestra.mobile_sdk.SdkValidation
import io.maestra.mobile_sdk.fromJsonTyped
import io.maestra.mobile_sdk.inapp.data.dto.GeoTargetingDto
import io.maestra.mobile_sdk.inapp.domain.models.*
import io.maestra.mobile_sdk.logger.MaestraLoggerImpl
import io.maestra.mobile_sdk.logger.maestraLogE
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.models.*
import io.maestra.mobile_sdk.models.operation.OperationResponseBaseInternal
import io.maestra.mobile_sdk.models.operation.request.LogResponseDto
import io.maestra.mobile_sdk.models.operation.request.SegmentationCheckRequest
import io.maestra.mobile_sdk.models.operation.response.SegmentationCheckResponse
import io.maestra.mobile_sdk.network.MaestraServiceGenerator
import io.maestra.mobile_sdk.network.WebViewContentRequest
import io.maestra.mobile_sdk.repository.MaestraPreferences
import io.maestra.mobile_sdk.toUrlQueryString
import io.maestra.mobile_sdk.utils.loggingRunCatching
import com.android.volley.DefaultRetryPolicy
import com.android.volley.DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
import com.android.volley.ParseError
import com.android.volley.Request
import com.android.volley.VolleyError
import com.google.gson.Gson
import kotlinx.coroutines.*
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

internal class GatewayManager(private val maestraServiceGenerator: MaestraServiceGenerator) {

    companion object {
        private const val TIMEOUT_DELAY = 60000
        private const val MAX_RETRIES = 0
        private const val MONITORING_DELAY = 5000
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private val HTTP_SERVER_ERRORS = 500..599

        private const val OPERATION_MOBILE_SDK_LOGS = "MobileSdk.Logs"
        private const val OPERATION_CHECK_PRODUCT_SEGMENTS = "Tracker.CheckProductSegments"
        private const val OPERATION_CHECK_CUSTOMER_SEGMENTS = "Tracker.CheckCustomerSegments"
    }

    private val gson by lazy { Gson() }
    private val gatewayScope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main + Job()) }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun getCustomerSegmentationsUrl(configuration: Configuration): String {
        return buildEventUrl(
            configuration = configuration,
            deviceUuid = MaestraPreferences.deviceUuid,
            shouldCountOffset = false,
            event = Event(
                eventType = EventType.SyncOperation(OPERATION_CHECK_CUSTOMER_SEGMENTS)
            )
        )
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun getProductSegmentationUrl(configuration: Configuration): String {
        return buildEventUrl(
            configuration = configuration,
            deviceUuid = MaestraPreferences.deviceUuid,
            shouldCountOffset = false,
            event = Event(
                eventType = EventType.SyncOperation(OPERATION_CHECK_PRODUCT_SEGMENTS)
            )
        )
    }

    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun getLogsUrl(configuration: Configuration): String {
        return buildEventUrl(
            configuration = configuration,
            deviceUuid = MaestraPreferences.deviceUuid,
            shouldCountOffset = false,
            event = Event(
                eventType = EventType.AsyncOperation(OPERATION_MOBILE_SDK_LOGS)
            )
        )
    }

    private fun getConfigUrl(configuration: Configuration): String {
        return "${SdkValidation.toBaseUrl(configuration.domain)}/mobile/byendpoint/${configuration.endpointId}.json"
    }

    /**
     * Resolves the host to use for operations endpoints using the priority:
     * 1. operationsDomainFromConfig — settings.baseAddresses.operations from the remote mobile config
     * 2. operationsDomain from Maestra.init configuration
     * 3. domain from Maestra.init configuration (fallback, preserves backward compatibility)
     */
    @VisibleForTesting(otherwise = VisibleForTesting.PRIVATE)
    internal fun resolveOperationsDomain(
        configuration: Configuration,
        operationsDomainFromConfig: String?,
    ): String {
        operationsDomainFromConfig
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        configuration.operationsDomain
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        return configuration.domain
    }

    private fun buildEventUrl(
        configuration: Configuration,
        deviceUuid: String,
        shouldCountOffset: Boolean,
        event: Event,
    ): String {
        val urlQueries: LinkedHashMap<String, String> = linkedMapOf(
            UrlQuery.DEVICE_UUID.value to deviceUuid,
        )

        when (event.eventType) {
            is EventType.AppInstalled,
            is EventType.AppInstalledWithoutCustomer,
            is EventType.AppInfoUpdated,
            is EventType.AppKeepalive,
            is EventType.PushClicked,
            is EventType.AsyncOperation,
            -> {
                urlQueries[UrlQuery.ENDPOINT_ID.value] = configuration.endpointId
                urlQueries[UrlQuery.OPERATION.value] = event.eventType.operation
                urlQueries[UrlQuery.TRANSACTION_ID.value] = event.transactionId
                urlQueries[UrlQuery.DATE_TIME_OFFSET.value] =
                    getTimeOffset(event.enqueueTimestamp, shouldCountOffset)
            }

            is EventType.TrackVisit -> {
                urlQueries[UrlQuery.TRANSACTION_ID.value] = event.transactionId
                urlQueries[UrlQuery.DATE_TIME_OFFSET.value] =
                    getTimeOffset(event.enqueueTimestamp, shouldCountOffset)
            }

            is EventType.SyncOperation -> {
                urlQueries[UrlQuery.ENDPOINT_ID.value] = configuration.endpointId
                urlQueries[UrlQuery.OPERATION.value] = event.eventType.operation
            }
        }

        val domain = resolveOperationsDomain(configuration, MaestraPreferences.operationsDomainFromConfig)
        val baseUrl = SdkValidation.toBaseUrl(domain)
        return "$baseUrl${event.eventType.endpoint}${urlQueries.toUrlQueryString()}"
    }

    fun sendAsyncEvent(
        configuration: Configuration,
        deviceUuid: String,
        event: Event,
        shouldCountOffset: Boolean,
        onResult: (AsyncEventSendResult) -> Unit,
    ) = enqueueEventRequest(
        configuration = configuration,
        deviceUuid = deviceUuid,
        event = event,
        shouldCountOffset = shouldCountOffset,
        onSuccess = { onResult(AsyncEventSendResult.DELIVERED) },
        onFailure = { onResult(AsyncEventSendResult.RETRY_LATER) },
        onVolleyError = { volleyError -> handleAsyncError(volleyError, onResult) },
    )

    fun <T : OperationResponseBaseInternal> sendEvent(
        configuration: Configuration,
        deviceUuid: String,
        event: Event,
        classOfT: Class<T>,
        shouldCountOffset: Boolean,
        onSuccess: (T) -> Unit,
        onError: (MaestraError) -> Unit,
    ) = sendEvent(
        configuration = configuration,
        deviceUuid = deviceUuid,
        event = event,
        shouldCountOffset = shouldCountOffset,
        onSuccess = { body -> handleSuccessResponse(body, onSuccess, onError, classOfT) },
        onError = onError,
    )

    fun sendEvent(
        configuration: Configuration,
        deviceUuid: String,
        event: Event,
        shouldCountOffset: Boolean,
        onSuccess: (String) -> Unit,
        onError: (MaestraError) -> Unit,
    ) = enqueueEventRequest(
        configuration = configuration,
        deviceUuid = deviceUuid,
        event = event,
        shouldCountOffset = shouldCountOffset,
        onSuccess = onSuccess,
        onFailure = onError,
        onVolleyError = { volleyError -> handleError(volleyError, onSuccess, onError) },
    )

    private fun enqueueEventRequest(
        configuration: Configuration,
        deviceUuid: String,
        event: Event,
        shouldCountOffset: Boolean,
        onSuccess: (String) -> Unit,
        onFailure: (MaestraError) -> Unit,
        onVolleyError: (VolleyError) -> Unit,
    ) {
        try {
            val requestType: Int = getRequestType(event.eventType)
            val url: String = buildEventUrl(configuration, deviceUuid, shouldCountOffset, event)
            val jsonRequest: JSONObject? = convertBodyToJson(event.body)
            val request = MaestraRequest(
                methodType = requestType,
                fullUrl = url,
                configuration = configuration,
                jsonRequest = jsonRequest,
                listener = {
                    MaestraLoggerImpl.d(this, "Event from background successful sent")
                    onSuccess.invoke(it.toString())
                },
                errorsListener = { volleyError ->
                    onVolleyError(volleyError)
                },
            ).apply {
                setShouldCache(false)
                retryPolicy = DefaultRetryPolicy(TIMEOUT_DELAY, MAX_RETRIES, DEFAULT_BACKOFF_MULT)
            }

            maestraServiceGenerator.addToRequestQueue(request)
        } catch (e: Exception) {
            MaestraLoggerImpl.e(this, "Sending event was failure with exception", e)
            onFailure.invoke(MaestraError.Unknown(e))
        }
    }

    private fun handleAsyncError(
        volleyError: VolleyError,
        onResult: (AsyncEventSendResult) -> Unit,
    ) {
        when (val statusCode = volleyError.networkResponse?.statusCode) {
            null -> {
                maestraLogI("[GD] decision: no response → keep")
                onResult(AsyncEventSendResult.RETRY_LATER)
            }

            HTTP_TOO_MANY_REQUESTS -> {
                maestraLogI("[GD] decision: HTTP $statusCode → keep")
                onResult(AsyncEventSendResult.THROTTLED)
            }

            in HTTP_SERVER_ERRORS -> {
                maestraLogI("[GD] decision: HTTP $statusCode → keep")
                onResult(AsyncEventSendResult.RETRY_LATER)
            }

            else -> handleError(
                volleyError = volleyError,
                onSuccess = {
                    maestraLogI("[GD] decision: HTTP $statusCode → delete")
                    onResult(AsyncEventSendResult.DELIVERED)
                },
                onError = { error ->
                    val result = if (isAsyncSent(error.statusCode)) {
                        AsyncEventSendResult.DISCARDED
                    } else {
                        AsyncEventSendResult.RETRY_LATER
                    }
                    val decision = if (result.isRemovedFromQueue) "delete" else "keep"
                    maestraLogI("[GD] decision: HTTP $statusCode → $decision")
                    onResult(result)
                },
            )
        }
    }

    private fun getRequestType(eventType: EventType): Int = when (eventType) {
        is EventType.AppInstalled,
        is EventType.AppInstalledWithoutCustomer,
        is EventType.AppInfoUpdated,
        is EventType.AppKeepalive,
        is EventType.PushClicked,
        is EventType.TrackVisit,
        is EventType.AsyncOperation,
        is EventType.SyncOperation,
        -> Request.Method.POST
    }

    private fun getTimeOffset(
        timeMls: Long,
        shouldCountOffset: Boolean,
    ): String = if (shouldCountOffset) {
        (System.currentTimeMillis() - timeMls).coerceAtLeast(0L).toString()
    } else {
        "0"
    }

    private fun <T : OperationResponseBaseInternal> handleSuccessResponse(
        data: String,
        onSuccess: (T) -> Unit,
        onError: (MaestraError) -> Unit,
        classOfT: Class<T>,
    ) = gatewayScope.launch {
        try {
            val body = convertJsonToBody(data, MaestraResponse::class.java)
            if (body.status != MaestraResponse.STATUS_VALIDATION_ERROR) {
                onSuccess.invoke(convertJsonToBody(data, classOfT))
            } else {
                val validationMessages = body.validationMessages ?: emptyList()
                onError.invoke(MaestraError.Validation(200, body.status, validationMessages))
            }
        } catch (e: Exception) {
            onError.invoke(MaestraError.Unknown(e))
        }
    }

    private fun handleError(
        volleyError: VolleyError,
        onSuccess: (String) -> Unit,
        onError: (MaestraError) -> Unit,
    ) = gatewayScope.launch {
        try {
            val error = volleyError.networkResponse
            if (error == null) {
                onError.invoke(MaestraError.UnknownServer())
                return@launch
            }
            val code = error.statusCode
            val errorData = error.data
            val errorBody: MaestraResponse? = errorData?.let { data ->
                convertJsonToBody(String(data), MaestraResponse::class.java)
            }

            when (val status = errorBody?.status) {
                null -> onError.invoke(MaestraError.UnknownServer())
                MaestraResponse.STATUS_SUCCESS,
                MaestraResponse.STATUS_TRANSACTION_ALREADY_PROCESSED,
                -> {
                    onSuccess.invoke(String(errorData))
                }

                MaestraResponse.STATUS_VALIDATION_ERROR -> onError.invoke(
                    MaestraError.Validation(
                        statusCode = code,
                        status = status,
                        validationMessages = errorBody.validationMessages ?: emptyList(),
                    )
                )

                MaestraResponse.STATUS_PROTOCOL_ERROR -> onError.invoke(
                    MaestraError.Protocol(
                        statusCode = code,
                        status = status,
                        errorMessage = errorBody.errorMessage,
                        errorId = errorBody.errorId,
                        httpStatusCode = errorBody.httpStatusCode,
                    )
                )

                MaestraResponse.STATUS_INTERNAL_SERVER_ERROR -> onError.invoke(
                    MaestraError.InternalServer(
                        statusCode = code,
                        status = status,
                        errorMessage = errorBody.errorMessage,
                        errorId = errorBody.errorId,
                        httpStatusCode = errorBody.httpStatusCode,
                    )
                )

                else -> onError.invoke(
                    MaestraError.UnknownServer(
                        statusCode = code,
                        status = status,
                        errorMessage = errorBody.errorMessage,
                        errorId = errorBody.errorId,
                        httpStatusCode = errorBody.httpStatusCode,
                    )
                )
            }
        } catch (e: Exception) {
            MaestraLoggerImpl.e(this, "Parsing server response was failure", e)
            onError.invoke(MaestraError.Unknown(e))
        }
    }

    private fun convertBodyToJson(body: String?): JSONObject? =
        if (body == null) {
            null
        } else {
            try {
                JSONObject(body)
            } catch (_: JSONException) {
                null
            }
        }

    private suspend fun <T> convertJsonToBody(
        data: String,
        classOfT: Class<T>,
    ) = withContext(Dispatchers.Default) { gson.fromJson(data, classOfT) }

    private fun isAsyncSent(statusCode: Int?) = statusCode?.let { code ->
        code < 300 || code in 400..499
    } ?: false

    suspend fun checkGeoTargeting(configuration: Configuration): GeoTargetingDto {
        return suspendCancellableCoroutine { continuation ->
            val request = MaestraRequest(
                Request.Method.GET,
                "${SdkValidation.toBaseUrl(configuration.domain)}/geo",
                configuration,
                null,
                { response ->
                    continuation.resumeFromJson<GeoTargetingDto>(
                        json = response.toString()
                    )
                },
                { error ->
                    continuation.resumeWithException(GeoError(error))
                }
            )
            continuation.invokeOnCancellation { request.cancel() }
            maestraServiceGenerator.addToRequestQueue(request)
        }
    }

    suspend fun checkProductSegmentation(
        configuration: Configuration,
        segmentation: ProductSegmentationRequestDto,
    ): ProductSegmentationResponseDto {
        return suspendCoroutine { continuation ->
            maestraServiceGenerator.addToRequestQueue(
                MaestraRequest(
                    Request.Method.POST,
                    getProductSegmentationUrl(configuration),
                    configuration,
                    convertBodyToJson(
                        gson.toJson(
                            segmentation,
                            ProductSegmentationRequestDto::class.java
                        )
                    )!!,
                    { response ->
                        continuation.resumeFromJson<ProductSegmentationResponseDto>(
                            json = response.toString()
                        )
                    },
                    { error ->
                        continuation.resumeWithException(ProductSegmentationError(error))
                    }
                )
            )
        }
    }

    suspend fun checkCustomerSegmentations(
        configuration: Configuration,
        segmentationCheckRequest: SegmentationCheckRequest,
    ): SegmentationCheckResponse {
        return suspendCancellableCoroutine { continuation ->
            val request = MaestraRequest(
                Request.Method.POST,
                getCustomerSegmentationsUrl(configuration),
                configuration,
                convertBodyToJson(
                    gson.toJson(
                        segmentationCheckRequest,
                        SegmentationCheckRequest::class.java
                    )
                )!!,
                { response ->
                    continuation.resumeFromJson<SegmentationCheckResponse>(
                        json = response.toString()
                    )
                },
                { error ->
                    continuation.resumeWithException(CustomerSegmentationError(error))
                }
            )
            continuation.invokeOnCancellation { request.cancel() }
            maestraServiceGenerator.addToRequestQueue(request)
        }
    }

    fun sendLogEvent(logs: LogResponseDto, configuration: Configuration) {
        try {
            val url = getLogsUrl(configuration)
            val jsonRequest: JSONObject? = convertBodyToJson(gson.toJson(logs))
            val request = MaestraRequest(
                methodType = Request.Method.POST,
                fullUrl = url,
                configuration = configuration,
                jsonRequest = jsonRequest,
                listener = {
                    Log.d("Success", "Sending logs success")
                },
                errorsListener = { volleyError ->
                    Log.e("Error", "Sending logs was failure with exception", volleyError)
                }
            ).apply {
                setShouldCache(false)
                retryPolicy =
                    DefaultRetryPolicy(MONITORING_DELAY, MAX_RETRIES, DEFAULT_BACKOFF_MULT)
            }
            maestraServiceGenerator.addToRequestQueue(request)
        } catch (e: Exception) {
            Log.e("Error", "Sending event was failure with exception", e)
        }
    }

    suspend fun fetchMobileConfig(configuration: Configuration): String {
        return suspendCoroutine { continuation ->
            maestraServiceGenerator.addToRequestQueue(
                MaestraRequest(
                    methodType = Request.Method.GET,
                    fullUrl = getConfigUrl(configuration),
                    configuration = configuration,
                    jsonRequest = null,
                    listener = { response ->
                        continuation.resume(response.toString())
                    },
                    errorsListener = { error ->
                        continuation.resumeWithException(error)
                    },
                )
            )
        }
    }

    suspend fun fetchWebViewContent(contentUrl: String): String {
        return suspendCancellableCoroutine { continuation ->
            try {
                val request = WebViewContentRequest(
                    url = contentUrl,
                    listener = { response -> continuation.resume(response) },
                    errorListener = { error -> continuation.resumeWithException(error) },
                )
                continuation.invokeOnCancellation { request.cancel() }
                maestraServiceGenerator.addToRequestQueue(request)
            } catch (e: Exception) {
                maestraLogE("Failed to fetch WebView content", e)
                continuation.resumeWithException(e)
            }
        }
    }

    private inline fun <reified T> Continuation<T>.resumeFromJson(json: String) {
        loggingRunCatching(null) {
            gson.fromJsonTyped<T>(json)
        }?.let { dto ->
            resume(dto)
        } ?: run {
            resumeWithException(
                ParseError(JSONException("Could not parse JSON: $json"))
            )
        }
    }
}
