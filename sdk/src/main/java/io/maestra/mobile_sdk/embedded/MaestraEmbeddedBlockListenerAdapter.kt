package io.maestra.mobile_sdk.embedded

/**
 * A [MaestraEmbeddedBlockListener] with empty methods, for Java hosts that override only some of
 * them.
 */
public abstract class MaestraEmbeddedBlockListenerAdapter : MaestraEmbeddedBlockListener {

    override fun onLoad(view: MaestraEmbeddedBlockView) {}

    override fun onEmpty(view: MaestraEmbeddedBlockView) {}

    override fun onFail(view: MaestraEmbeddedBlockView, reason: MaestraEmbeddedBlockFailReason) {}
}
