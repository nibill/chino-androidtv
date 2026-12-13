package cloud.nalet.chino.tv.ui.player

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Issue 70: the video decoder starts on the view's surface alone, never on
 * Media3's placeholder, so a TV decoder that chooses its output path as it
 * is configured chooses the video path. What only a TV shows - the output
 * path its decoder takes, the TV's HDR mode, the video layer composed by the
 * display hardware - is not tested here: these tests check the renderer the
 * players are built with, with Media3's settings, and its answers.
 */
@RunWith(RobolectricTestRunner::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SurfaceFirstVideoTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun DefaultRenderersFactory.renderers(): List<Renderer> = createRenderers(
        Handler(Looper.getMainLooper()),
        object : VideoRendererEventListener {},
        object : AudioRendererEventListener {},
        { },
        { },
    ).toList()

    /** A private field of [obj] or of a class it extends. */
    private fun field(obj: Any, name: String): Any? {
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            val f = c.declaredFields.firstOrNull { it.name == name }
            if (f != null) return f.apply { isAccessible = true }.get(obj)
            c = c.superclass
        }
        error("no field $name on ${obj.javaClass.name}")
    }

    private fun codecAdapterFactoryOf(factory: DefaultRenderersFactory): Any? =
        DefaultRenderersFactory::class.java.getDeclaredMethod("getCodecAdapterFactory").apply { isAccessible = true }.invoke(factory)

    @Test
    fun `the factory hands out Media3's renderers, the video one swapped for the surface-first one`() {
        for (mode in listOf(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF, DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)) {
            val media3 = DefaultRenderersFactory(ctx).setExtensionRendererMode(mode).renderers().map { it.javaClass }
            val ours = SurfaceFirstRenderersFactory(ctx).setExtensionRendererMode(mode).renderers().map { it.javaClass }
            assertEquals(
                media3.map { if (it == MediaCodecVideoRenderer::class.java) SurfaceFirstVideoRenderer::class.java else it },
                ours,
            )
            assertEquals(1, ours.count { it == SurfaceFirstVideoRenderer::class.java })
        }
    }

    @Test
    fun `the surface-first renderer keeps the factory's settings`() {
        val selector = MediaCodecSelector.DEFAULT
        val factory = SurfaceFirstRenderersFactory(ctx)
            .setMediaCodecSelector(selector)
            .setEnableDecoderFallback(true)
            .setAllowedVideoJoiningTimeMs(1_234) as SurfaceFirstRenderersFactory
        val video = factory.renderers().filterIsInstance<SurfaceFirstVideoRenderer>().single()
        assertSame(selector, field(video, "mediaCodecSelector"))
        assertEquals(true, field(video, "enableDecoderFallback"))
        assertEquals(1_234L, field(field(video, "videoFrameReleaseControl")!!, "allowedJoiningTimeMs"))
        assertEquals(DefaultRenderersFactory.MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY, field(video, "maxDroppedFramesToNotify"))
        assertSame(codecAdapterFactoryOf(factory), field(video, "codecAdapterFactory"))
    }

    @Test
    fun `the surface-first renderer has Media3's defaults where nothing is set`() {
        val media3 = DefaultRenderersFactory(ctx).renderers().filterIsInstance<MediaCodecVideoRenderer>().single()
        val ours = SurfaceFirstRenderersFactory(ctx).renderers().filterIsInstance<SurfaceFirstVideoRenderer>().single()
        for (name in listOf("enableDecoderFallback", "maxDroppedFramesToNotify")) assertEquals(name, field(media3, name), field(ours, name))
        assertSame(field(media3, "mediaCodecSelector"), field(ours, "mediaCodecSelector"))
        assertEquals(
            field(field(media3, "videoFrameReleaseControl")!!, "allowedJoiningTimeMs"),
            field(field(ours, "videoFrameReleaseControl")!!, "allowedJoiningTimeMs"),
        )
        assertEquals(field(media3, "codecAdapterFactory")!!.javaClass, field(ours, "codecAdapterFactory")!!.javaClass)
    }

    @Test
    fun `a title's player is built with the surface-first renderer`() {
        val player = streamPlayerBuilder(ctx, DefaultMediaSourceFactory(ctx)).build()
        try {
            val videos = (0 until player.rendererCount).filter { player.getRendererType(it) == C.TRACK_TYPE_VIDEO }.map { player.getRenderer(it) }
            assertTrue(videos.any { it is SurfaceFirstVideoRenderer })
            assertFalse(videos.any { it.javaClass == MediaCodecVideoRenderer::class.java })
        } finally {
            player.release()
        }
    }

    /** Media3's own renderer, its answers reachable. */
    private class Media3Video(context: Context) : MediaCodecVideoRenderer(context, MediaCodecSelector.DEFAULT) {
        fun initsCodec(info: MediaCodecInfo) = shouldInitCodec(info)
    }

    private fun decoder(name: String) = MediaCodecInfo.newInstance(
        name, MimeTypes.VIDEO_H265, MimeTypes.VIDEO_H265, null, true, false, true, false, false,
    )

    private fun renderer() = SurfaceFirstRenderersFactory(ctx).renderers().filterIsInstance<SurfaceFirstVideoRenderer>().single()
        .apply { init(0, PlayerId.UNSET, Clock.DEFAULT) }

    @Test
    fun `every decoder is built anew on a new surface, never handed one while it runs`() {
        val video = renderer()
        for (name in listOf("OMX.MTK.VIDEO.DECODER.HEVC", "c2.android.hevc.decoder", "OMX.google.h264.decoder")) {
            assertTrue(name, video.codecNeedsSetOutputSurfaceWorkaround(name))
        }
        assertFalse(video.shouldUseDetachedSurface(decoder("OMX.MTK.VIDEO.DECODER.HEVC")))
    }

    @Test
    fun `no decoder is built before the view's surface is there, where Media3's would start on its placeholder`() {
        val info = decoder("OMX.MTK.VIDEO.DECODER.HEVC")
        assertTrue("Media3's renderer starts without a surface", Media3Video(ctx).apply { init(0, PlayerId.UNSET, Clock.DEFAULT) }.initsCodec(info))
        assertFalse(renderer().shouldInitCodec(info))
    }

    @Test
    fun `a decoder is built once the view's surface is there, and not once it is gone`() {
        val info = decoder("OMX.MTK.VIDEO.DECODER.HEVC")
        val video = renderer()
        val surface = Surface(SurfaceTexture(0))
        try {
            video.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, surface)
            assertTrue(video.shouldInitCodec(info))
            // The view's surface destroyed: the app gone to the background.
            video.handleMessage(Renderer.MSG_SET_VIDEO_OUTPUT, null)
            assertFalse(video.shouldInitCodec(info))
        } finally {
            surface.release()
        }
    }
}
