package io.maestra.mobile_sdk.pushes.handler.image

/**
 * Default implementation of error handling on image loading
 */
public fun MaestraImageFailureHandler.Companion.default(): MaestraImageFailureHandler = DefaultStrategy

private val DefaultStrategy: MaestraImageFailureHandler = ApplyDefaultStrategyImpl()
