package io.maestra.mobile_sdk.models.operation.adapters

import io.maestra.mobile_sdk.models.operation.response.CatalogProductListResponse
import io.maestra.mobile_sdk.models.operation.response.ProductListItemResponse
import io.maestra.mobile_sdk.utils.LoggingExceptionHandler
import com.google.gson.Gson
import com.google.gson.TypeAdapter
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter

internal class ProductListResponseAdapter : TypeAdapter<Any>() {

    private val gson by lazy { Gson() }

    override fun write(out: JsonWriter?, value: Any?) {
        LoggingExceptionHandler.runCatching {
            if (value == null) {
                out?.nullValue()
            } else {
                out?.jsonValue(gson.toJson(value))
            }
        }
    }

    override fun read(`in`: JsonReader?): Any? = `in`?.let { reader ->
        LoggingExceptionHandler.runCatching(defaultValue = null) {
            when (reader.peek()) {
                JsonToken.NULL -> {
                    reader.nextNull()
                    return@runCatching null
                }
                JsonToken.BEGIN_ARRAY -> {
                    gson.fromJson<List<ProductListItemResponse>?>(
                        reader,
                        object : TypeToken<List<ProductListItemResponse>?>() {}.type
                    )
                }
                JsonToken.BEGIN_OBJECT -> {
                    gson.fromJson<CatalogProductListResponse?>(
                        reader,
                        CatalogProductListResponse::class.java
                    )
                }
                else -> null
            }
        }
    }
}
