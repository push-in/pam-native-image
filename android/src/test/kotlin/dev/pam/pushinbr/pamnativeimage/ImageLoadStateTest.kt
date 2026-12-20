package dev.pam.pushinbr.pamnativeimage

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageLoadStateTest {
    private val root: File = Files.createTempDirectory("pam-image-files").toFile()
    private val outside: File = Files.createTempDirectory("pam-image-outside").toFile()

    @After
    fun cleanUp() {
        root.deleteRecursively()
        outside.deleteRecursively()
    }

    @Test
    fun httpsSourcesPassThrough() {
        assertEquals("https://cdn.example.test/a.webp", resolveImageSource(root, "https://cdn.example.test/a.webp"))
    }

    @Test
    fun relativeSourcesResolveInsideTheSandbox() {
        assertEquals(File(root.canonicalFile, "images/poster.png"), resolveImageSource(root, "images/poster.png"))
    }

    @Test
    fun sourcesOutsideTheSandboxResolveToNullInsteadOfThrowing() {
        // CustomView::make('image.cached', [...]) skips NativeImage's checks, so any of these can arrive.
        assertNull(resolveImageSource(root, "../escape.png"))
        assertNull(resolveImageSource(root, "images/../../escape.png"))
        assertNull(resolveImageSource(root, ""))
        assertNull(resolveImageSource(root, "."))
    }

    @Test
    fun aSymlinkOutOfTheSandboxResolvesToNull() {
        val secret = File(outside, "secret.png").apply { writeText("x") }
        Files.createSymbolicLink(File(root, "link.png").toPath(), secret.toPath())
        Files.createSymbolicLink(File(root, "dir").toPath(), outside.toPath())

        assertNull(resolveImageSource(root, "link.png"))
        assertNull(resolveImageSource(root, "dir/secret.png"))
    }

    @Test
    fun thePlaceholderShowsUntilTheSourceLoads() {
        val state = ImageLoadState<String>()
        val load = state.begin()

        assertEquals("placeholder", state.placeholderLoaded(load, "placeholder"))
        state.sourceLoaded(load)
        assertNull(state.sourceFailed(load))
    }

    @Test
    fun aPlaceholderThatArrivesAfterTheSourceIsNotShown() {
        val state = ImageLoadState<String>()
        val load = state.begin()

        state.sourceLoaded(load)
        assertNull(state.placeholderLoaded(load, "placeholder"))
    }

    @Test
    fun theSourceFailingPutsThePlaceholderBack() {
        val state = ImageLoadState<String>()
        val load = state.begin()

        state.placeholderLoaded(load, "placeholder")
        assertEquals("placeholder", state.sourceFailed(load))
    }

    @Test
    fun aPlaceholderThatArrivesAfterAFailureIsShown() {
        val state = ImageLoadState<String>()
        val load = state.begin()

        assertNull(state.sourceFailed(load))
        assertEquals("placeholder", state.placeholderLoaded(load, "placeholder"))
    }

    @Test
    fun resultsOfAReplacedLoadAreDropped() {
        val state = ImageLoadState<String>()
        val first = state.begin()
        state.placeholderLoaded(first, "old placeholder")
        val second = state.begin()

        assertNull(state.placeholderLoaded(first, "old placeholder"))
        state.sourceLoaded(first)
        assertNull(state.sourceFailed(second))
        assertEquals("new placeholder", state.placeholderLoaded(second, "new placeholder"))
        assertEquals("new placeholder", state.sourceFailed(second))
    }
}
