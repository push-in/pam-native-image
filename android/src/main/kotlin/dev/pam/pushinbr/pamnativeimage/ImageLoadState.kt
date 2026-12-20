package dev.pam.pushinbr.pamnativeimage

import java.io.File

/** HTTPS URLs pass through; any other value is a file inside [root], or null when it leaves it. */
internal fun resolveImageSource(root: File, value: String): Any? {
    if (value.startsWith("https://")) return value
    if (value.isEmpty()) return null
    val canonicalRoot = root.canonicalFile
    val file = File(canonicalRoot, value).canonicalFile
    return if (file.path.startsWith(canonicalRoot.path + File.separator)) file else null
}

/**
 * Which image a view shows while a source and its placeholder load side by side.
 *
 * The placeholder shows until the source loads, and stays when the source fails.
 * Results of a load that a newer [begin] replaced are dropped. Every method returns
 * the image to show now, or null to leave the view as it is.
 */
internal class ImageLoadState<I : Any> {
    private var generation = 0
    private var placeholder: I? = null
    private var loaded = false

    fun begin(): Int {
        generation++
        placeholder = null
        loaded = false
        return generation
    }

    fun placeholderLoaded(load: Int, image: I): I? {
        if (load != generation) return null
        placeholder = image
        return if (loaded) null else image
    }

    fun sourceLoaded(load: Int) {
        if (load == generation) loaded = true
    }

    fun sourceFailed(load: Int): I? = if (load == generation && !loaded) placeholder else null
}
