package io.maestra.mobile_sdk.network

import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.di.MaestraDI
import io.maestra.mobile_sdk.logger.maestraLogD
import io.maestra.mobile_sdk.models.MaestraRequest
import io.maestra.mobile_sdk.models.withMaskedTrackingIds
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.VolleyLog
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

internal class MaestraServiceGenerator(private val requestQueue: RequestQueue) {

    init {
        LoggingExceptionHandler.runCatching {
            VolleyLog.DEBUG = MaestraDI.appModule.isDebug()
            Maestra.maestraScope.launch {
                bindRequestQueueWithMaestraScope()
            }
        }
    }

    private suspend fun bindRequestQueueWithMaestraScope() =
        suspendCancellableCoroutine<Unit> { continuation ->
            continuation.invokeOnCancellation {
                requestQueue.cancelAll { request -> request !is WebViewContentRequest }
            }
        }

    internal fun addToRequestQueue(request: MaestraRequest) = LoggingExceptionHandler.runCatching {
        requestQueue.let { requestQueue ->
            requestQueue.add(request)
            logMaestraRequest(request)
        }
    }

    internal fun addToRequestQueue(request: Request<*>) = LoggingExceptionHandler.runCatching {
        requestQueue.add(request)
        maestraLogD(
            """
            ---> Method: ${request.method} ${request.url}
            ---> End of request
            """.trimIndent()
        )
    }

    private fun logMaestraRequest(request: MaestraRequest) {
        LoggingExceptionHandler.runCatching {
            val builder = StringBuilder()
            builder.appendLine("---> Method: ${request.methodType} ${request.fullUrl}")
            builder.appendLine(request.headers
                .map { (key, value) -> "$key: $value" }
                .joinToString(separator = System.getProperty("line.separator") ?: "\n"))
            builder.appendLine(request.jsonRequest?.toString()?.withMaskedTrackingIds())
            builder.append("---> End of request")

            maestraLogD(builder.toString())
        }
    }
}
