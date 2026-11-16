package io.maestra.example

import android.app.AlertDialog
import android.content.Context
import io.maestra.mobile_sdk.Maestra
import io.maestra.mobile_sdk.models.MaestraError
import io.maestra.mobile_sdk.models.operation.Ids
import io.maestra.mobile_sdk.models.operation.request.OperationBodyRequest
import io.maestra.mobile_sdk.models.operation.request.ProductRequest
import io.maestra.mobile_sdk.models.operation.request.RecommendationRequest
import io.maestra.mobile_sdk.models.operation.request.ViewProductRequest
import io.maestra.mobile_sdk.models.operation.response.OperationResponse

// https://developers.maestra.io/docs/android-integration-of-actions
// Fire-and-forget async operation with an empty JSON body.
fun sendAsyncOperationWithEmptyBody(context: Context, operationSystemName: String) {
    Maestra.executeAsyncOperation(
        context = context,
        operationSystemName = operationSystemName,
        operationBodyJson = "{}"
    )
}

fun sendAsync(type: AsyncOperationType, context: Context) {
    when (type) {
        AsyncOperationType.OPERATION_BODY -> viewProductAsync(context)
        AsyncOperationType.OPERATION_BODY_JSON -> viewProductAsyncJson(context)
    }
}

fun sendSync(type: SyncOperationType, context: Context) {
    when (type) {
        SyncOperationType.OPERATION_BODY -> getProductRecoSync(context)
        SyncOperationType.OPERATION_BODY_JSON -> getProductRecoSyncJsonBody(context)
        SyncOperationType.OPERATION_BODY_WITH_CUSTOM_RESPONSE -> getProductRecoSyncWithCustomClassOnResponse(
            context
        )
    }
}

private fun viewProductAsync(context: Context) {
    Maestra.executeAsyncOperation(
        context = context,
        operationSystemName = "viewProduct",
        operationBody = OperationBodyRequest(
            viewProductRequest = ViewProductRequest(
                product = ProductRequest(
                    ids = Ids("website" to "12345")
                )
            )
        )
    )
}

private fun viewProductAsyncJson(context: Context) {
    Maestra.executeAsyncOperation(
        context = context,
        operationSystemName = "viewProduct",
        operationBodyJson = """{
                    "viewProduct": {
                       "product": {
                          "ids": {
                            "website": "123"
                            }
                        }
                    }
            }"""
    )
}

private fun getProductRecoSync(context: Context) {
    Maestra.executeSyncOperation(
        context = context,
        operationSystemName = "productReco.sync",
        operationBody = OperationBodyRequest(
            recommendation = RecommendationRequest(
                limit = 3,
                product = ProductRequest(
                    ids = Ids("website" to "12345")
                )
            )
        ),
        onSuccess = { response -> handleSuccess(context, response, null) },
        onError = { error -> handleError(context, error) }
    )
}

private fun getProductRecoSyncJsonBody(context: Context) {
    Maestra.executeSyncOperation(
        context = context,
        operationSystemName = "productReco.sync",
        operationBodyJson = """{
	"recommendation": {
		"limit": 3,
		"product": {
			"ids": {
				"website": "12345"
			}
		}
	}
}""",
        onSuccess = { response -> handleSuccess(context, null, response) },
        onError = { error -> handleError(context, error) }
    )
}

private fun getProductRecoSyncWithCustomClassOnResponse(context: Context) {
    Maestra.executeSyncOperation(
        context = context,
        operationSystemName = "productReco.sync",
        operationBody = OperationBodyRequest(
            recommendation = RecommendationRequest(
                limit = 3,
                product = ProductRequest(
                    ids = Ids("website" to "12345")
                )
            )
        ),
        classOfV = OperationResponse::class.java,
        onSuccess = { },
        onError = { }
    )
}

fun handleSuccess(
    context: Context,
    response: OperationResponse? = null,
    responseString: String? = null
) {
    val result = response ?: responseString
    AlertDialog.Builder(context)
        .setTitle("Success")
        .setMessage("Operation completed successfully: ${result.toString()}")
        .setPositiveButton("OK") { dialog, _ ->
            dialog.dismiss()
        }
        .show()
}

fun handleError(context: Context, error: MaestraError) {
    AlertDialog.Builder(context)
        .setTitle("Error")
        .setMessage("Operation failed: $error")
        .setPositiveButton("OK") { dialog, _ ->
            dialog.dismiss()
        }
        .show()
}

