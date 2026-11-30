package io.maestra.mobile_sdk.embedded

import io.maestra.mobile_sdk.models.operation.request.FailureReason

internal sealed class EmbeddedBlockState {

    data object Loading : EmbeddedBlockState()

    data object Ready : EmbeddedBlockState()

    data object Empty : EmbeddedBlockState()

    data class Failed(val reason: MaestraEmbeddedBlockFailReason) : EmbeddedBlockState() {
        constructor(code: FailureReason) : this(code.toEmbeddedBlockFailReason())
    }

    val nothingToShow: Boolean
        get() = this is Empty || this is Failed
}
