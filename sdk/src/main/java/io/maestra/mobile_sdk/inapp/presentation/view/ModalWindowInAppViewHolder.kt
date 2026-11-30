package io.maestra.mobile_sdk.inapp.presentation.view

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.isVisible
import io.maestra.mobile_sdk.R
import io.maestra.mobile_sdk.inapp.domain.models.Element
import io.maestra.mobile_sdk.inapp.domain.models.InAppType
import io.maestra.mobile_sdk.inapp.domain.models.InAppTypeWrapper
import io.maestra.mobile_sdk.inapp.domain.models.Layer
import io.maestra.mobile_sdk.inapp.presentation.InAppCallback
import io.maestra.mobile_sdk.inapp.presentation.MaestraView
import io.maestra.mobile_sdk.logger.maestraLogI
import io.maestra.mobile_sdk.removeChildById

internal class ModalWindowInAppViewHolder(
    wrapper: InAppTypeWrapper<InAppType.ModalWindow>,
    controller: InAppViewHolder.InAppController,
    inAppCallback: InAppCallback,
) : AbstractInAppViewHolder<InAppType.ModalWindow>(wrapper, controller, inAppCallback) {

    private var currentBackground: ViewGroup? = null

    override fun bind() {
        wrapper.inAppType.elements.forEach { element ->
            when (element) {
                is Element.CloseButton -> {
                    val inAppCrossView = InAppCrossView(
                        currentDialog.context,
                        element
                    ).apply {
                        setOnClickListener {
                            inAppCallback.onInAppDismissed(wrapper.inAppType.inAppId)
                            maestraLogI("In-app dismissed by close click")
                            inAppController.close()
                        }
                    }
                    inAppLayout.addView(inAppCrossView)
                    inAppCrossView.prepareViewForModalWindow(inAppLayout)
                }
            }
        }
        currentBackground?.apply {
            setOnClickListener {
                inAppCallback.onInAppDismissed(wrapper.inAppType.inAppId)
                maestraLogI("In-app dismissed by background click")
                inAppController.close()
            }

            isVisible = true
        }
    }

    override fun addUrlSource(layer: Layer.ImageLayer, inAppCallback: InAppCallback) {
        super.addUrlSource(layer, inAppCallback)
        when (layer.source) {
            is Layer.ImageLayer.Source.UrlSource -> {
                InAppImageView(currentDialog.context).also { inAppImageView ->
                    inAppImageView.visibility = View.INVISIBLE
                    inAppLayout.addView(inAppImageView)
                    inAppImageView.prepareViewForModalWindow(inAppLayout)
                    preparedImages[inAppImageView] = false
                    getImageFromCache(layer.source.url, inAppImageView)
                }
            }
        }
    }

    override fun show(currentRoot: MaestraView) {
        super.show(currentRoot)
        maestraLogI("Try to show in-app with id ${wrapper.inAppType.inAppId}")
        wrapper.inAppType.layers.forEach { layer ->
            when (layer) {
                is Layer.ImageLayer -> {
                    addUrlSource(layer, inAppCallback)
                }
                else -> {}
            }
        }
        maestraLogI("Show ${wrapper.inAppType.inAppId} on ${this.hashCode()}")
        currentDialog.requestFocus()
        val backAction = {
            inAppCallback.onInAppDismissed(wrapper.inAppType.inAppId)
            maestraLogI("In-app dismissed by back press")
            inAppController.close()
        }
        bindBackAction(currentRoot, backAction)
    }

    override fun initView(currentRoot: ViewGroup) {
        super.initView(currentRoot)
        currentDialog.removeChildById(R.id.inapp_background_layout)
        currentBackground = LayoutInflater.from(currentRoot.context)
            .inflate(R.layout.maestra_blur_layout, currentRoot, false) as FrameLayout
        currentDialog.addView(currentBackground, 0)
    }
}
