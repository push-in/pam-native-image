package dev.pam.pushinbr.pamnativeimage

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import coil3.asDrawable
import coil3.dispose
import coil3.imageLoader
import coil3.load
import coil3.request.CachePolicy
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.target
import coil3.size.ViewSizeResolver
import dev.pam.nativeapp.protocol.WireMap
import dev.pam.nativeapp.protocol.WireValue
import dev.pam.nativeapp.views.NativeViewFactory

class CachedImageFactory(private val applicationContext: Context) : NativeViewFactory {
    override fun create(context: Context, emit: (ByteArray) -> Unit): View = CachedImageView(context, emit)
    override fun update(view: View, properties: Map<String, WireValue>) = (view as CachedImageView).update(properties)
    override fun release(view: View) = (view as CachedImageView).release()

    private inner class CachedImageView(context: Context, private val emit: (ByteArray) -> Unit) : ImageView(context) {
        private var source = ""
        private var placeholderSource = ""
        private val state = ImageLoadState<Drawable>()
        private var placeholderRequest: Disposable? = null

        fun update(values: Map<String, WireValue>) {
            scaleType = when (values.integer("contentMode", 1)) { 2L -> ScaleType.CENTER_CROP; 3L -> ScaleType.FIT_XY; 4L -> ScaleType.CENTER; else -> ScaleType.FIT_CENTER }
            val next = values.text("source")
            val nextPlaceholder = values.text("placeholder")
            if (next == source && nextPlaceholder == placeholderSource) return
            source = next
            placeholderSource = nextPlaceholder
            placeholderRequest?.dispose()
            placeholderRequest = null
            val load = state.begin()
            val root = applicationContext.filesDir
            val data = resolveImageSource(root, next)
            if (data == null) {
                // A source outside the sandbox reports Failed, as on iOS, instead of throwing on the UI thread.
                dispose()
                setImageDrawable(null)
                emit(mapOf("event" to WireValue.Integer(2), "message" to WireValue.Text("Invalid image source")))
            } else {
                val policy = values.integer("cachePolicy", 1)
                // Coil clears the view when this request starts and when it fails without an error image;
                // the placeholder below is shown after the start and put back on failure.
                load(data) {
                    crossfade(values.integer("crossfadeMillis", 120).coerceIn(0, 1000).toInt())
                    memoryCachePolicy(if (policy == 3L || policy == 4L) CachePolicy.DISABLED else CachePolicy.ENABLED)
                    diskCachePolicy(if (policy == 2L || policy == 4L) CachePolicy.DISABLED else CachePolicy.ENABLED)
                    listener(
                        onSuccess = { _, result ->
                            state.sourceLoaded(load)
                            emit(mapOf("event" to WireValue.Integer(1), "width" to WireValue.Integer(result.image.width.toLong()), "height" to WireValue.Integer(result.image.height.toLong())))
                        },
                        onError = { _, result ->
                            state.sourceFailed(load)?.let(::setImageDrawable)
                            emit(mapOf("event" to WireValue.Integer(2), "message" to WireValue.Text(result.throwable.message.orEmpty())))
                        },
                    )
                }
            }
            val placeholderData = if (nextPlaceholder.isEmpty()) null else resolveImageSource(root, nextPlaceholder)
            if (placeholderData != null) {
                // Decoded off the UI thread by the same loader and caches, sized to this view.
                placeholderRequest = context.imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(placeholderData)
                        .size(ViewSizeResolver(this))
                        .target(onSuccess = { image -> state.placeholderLoaded(load, image.asDrawable(resources))?.let(::setImageDrawable) })
                        .build(),
                )
            }
        }

        fun release() {
            placeholderRequest?.dispose()
            placeholderRequest = null
            dispose()
            setImageDrawable(null)
            source = ""
            placeholderSource = ""
            state.begin()
        }

        private fun emit(values: Map<String, WireValue>) = emit(WireMap.encode(values))
        private fun Map<String, WireValue>.text(key: String) = (get(key) as? WireValue.Text)?.value.orEmpty()
        private fun Map<String, WireValue>.integer(key: String, fallback: Long) = (get(key) as? WireValue.Integer)?.value ?: fallback
    }
}
