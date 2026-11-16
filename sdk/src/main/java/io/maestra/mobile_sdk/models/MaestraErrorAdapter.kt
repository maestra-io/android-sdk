package io.maestra.mobile_sdk.models

import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import com.google.gson.Gson
import com.google.gson.TypeAdapter
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

internal class MaestraErrorAdapter : TypeAdapter<MaestraError?>() {

    private companion object {
        const val SERVER_ERROR_TYPE = "MaestraError"
    }

    private val gson by lazy { Gson() }

    private val errorJsonNames = mapOf(
        MaestraError.Validation::class to SERVER_ERROR_TYPE,
        MaestraError.Protocol::class to SERVER_ERROR_TYPE,
        MaestraError.InternalServer::class to SERVER_ERROR_TYPE,
        MaestraError.UnknownServer::class to "NetworkError",
        MaestraError.Unknown::class to "InternalError",
    )

    override fun write(out: JsonWriter?, value: MaestraError?) {
        if (value == null) {
            out?.nullValue()
        } else {
            out?.beginObject()
                ?.name("type")
                ?.value(errorJsonNames[value::class])
                ?.name("data")
                ?.writeErrorObject(value)
                ?.endObject()
        }
    }

    override fun read(`in`: JsonReader?): MaestraError? = `in`?.let { reader ->
        LoggingExceptionHandler.runCatching(defaultValue = null) {
            reader.beginObject()
            val error = when (reader.nextString()) {
                SERVER_ERROR_TYPE -> {
                    val statusCode = reader.nextInt()
                    when (statusCode) {
                        200 -> MaestraError.Validation(
                            statusCode = reader.nextInt(),
                            status = reader.nextString(),
                            validationMessages = validationErrors(reader),
                        )
                        400, 401, 403, 429 -> MaestraError.Protocol(
                            statusCode = reader.nextInt(),
                            status = reader.nextString(),
                            errorMessage = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                            errorId = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                            httpStatusCode = if (reader.peek() == JsonToken.NUMBER) reader.nextInt() else null,
                        )
                        500, 503 -> MaestraError.InternalServer(
                            statusCode = reader.nextInt(),
                            status = reader.nextString(),
                            errorMessage = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                            errorId = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                            httpStatusCode = if (reader.peek() == JsonToken.NUMBER) reader.nextInt() else null,
                        )
                        else -> null
                    }
                }
                "NetworkError" -> MaestraError.UnknownServer(
                    statusCode = reader.nextInt(),
                    status = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                    errorMessage = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                    errorId = if (reader.peek() == JsonToken.STRING) reader.nextString() else null,
                    httpStatusCode = if (reader.peek() == JsonToken.NUMBER) reader.nextInt() else null,
                )
                "InternalError" -> MaestraError.Unknown().apply { reader.skipValue() }
                else -> null
            }
            reader.endObject()
            error
        }
    }

    private fun validationErrors(
        reader: JsonReader
    ): List<ValidationMessage> = LoggingExceptionHandler.runCatching(defaultValue = listOf()) {
        gson.fromJson<List<ValidationMessage>>(
            reader,
            object : TypeToken<List<ValidationMessage>>() {}.type,
        )
    }

    private fun JsonWriter.writeErrorObject(value: MaestraError) = beginObject().apply {
        when (value) {
            is MaestraError.Validation -> name("statusCode").value(value.statusCode)
                .name("status").value(value.status)
                .name("validationMessages").jsonValue(gson.toJson(value.validationMessages))
            is MaestraError.Protocol -> name("statusCode").value(value.statusCode)
                .name("status").value(value.status)
                .name("errorMessage").value(value.errorMessage)
                .name("errorId").value(value.errorId)
                .name("httpStatusCode").value(value.httpStatusCode)
            is MaestraError.InternalServer -> name("statusCode").value(value.statusCode)
                .name("status").value(value.status)
                .name("errorMessage").value(value.errorMessage)
                .name("errorId").value(value.errorId)
                .name("httpStatusCode").value(value.httpStatusCode)
            is MaestraError.UnknownServer -> name("statusCode").value(value.statusCode)
                .name("status").value(value.status)
                .name("errorMessage").value(value.errorMessage)
                .name("errorId").value(value.errorId)
                .name("httpStatusCode").value(value.httpStatusCode)
            is MaestraError.Unknown -> name("errorName").value(value.throwable?.javaClass?.canonicalName)
                .name("errorMessage").value(value.throwable?.localizedMessage)
        }
    }.endObject()
}
