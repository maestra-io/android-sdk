package io.maestra.mobile_sdk.embedded

/**
 * Receives the outcome of a [MaestraEmbeddedBlockView]. Every method has an empty default, and
 * all of them are called on the main thread. The block applies its own behavior before the call.
 */
public interface MaestraEmbeddedBlockListener {

    /** The content is shown. */
    public fun onLoad(view: MaestraEmbeddedBlockView) {}

    /** The place has nothing to show; the block collapsed. */
    public fun onEmpty(view: MaestraEmbeddedBlockView) {}

    /**
     * The block could not get or show its content; the block collapsed or shows the error view.
     * [reason] is one of the [MaestraEmbeddedBlockFailReason] constants.
     */
    public fun onFail(view: MaestraEmbeddedBlockView, reason: MaestraEmbeddedBlockFailReason) {}
}
