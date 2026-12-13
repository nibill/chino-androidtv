package cloud.nalet.chino.tv.ui.player

import android.content.Context
import android.os.Handler
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener

/*
 * The video decoder starts on the picture's own surface, never on a stand-in
 * (issue 70). A player is built and prepared before its view's surface is
 * there; Media3 would start the decoder on a placeholder surface and hand it
 * the view's surface afterwards. A TV decoder may choose its output path
 * once, as it is configured: on the placeholder it takes the graphics path
 * and stays on it after the switch, so an HDR title plays without the TV's
 * HDR mode, composed by the GPU at the graphics plane's resolution.
 *
 * So for every device: no decoder until the view's surface is there, and a
 * new one on each new surface. Until then the video renderer counts as ready
 * and skips the video up to the last key frame at or before the playhead, as
 * Media3 does where it has no placeholder; the decoder that starts on the
 * surface starts from that key frame. The cost is one decoder start more
 * when the surface changes: back from the background.
 */

/** Media3's video renderer, but its decoder starts on the view's surface
 *  alone, and is built anew on a new surface. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class SurfaceFirstVideoRenderer(
    context: Context,
    codecAdapterFactory: androidx.media3.exoplayer.mediacodec.MediaCodecAdapter.Factory,
    mediaCodecSelector: MediaCodecSelector,
    allowedJoiningTimeMs: Long,
    enableDecoderFallback: Boolean,
    eventHandler: Handler?,
    eventListener: VideoRendererEventListener?,
    maxDroppedFramesToNotify: Int,
) : MediaCodecVideoRenderer(
    context,
    codecAdapterFactory,
    mediaCodecSelector,
    allowedJoiningTimeMs,
    enableDecoderFallback,
    eventHandler,
    eventListener,
    maxDroppedFramesToNotify,
) {
    /** True for every decoder: no placeholder surface, and on a change of
     *  surface the decoder is released and built on the new one, never
     *  handed the new surface while it runs. */
    public override fun codecNeedsSetOutputSurfaceWorkaround(name: String): Boolean = true

    /** Never configured without a surface, to be given one later. */
    public override fun shouldUseDetachedSurface(codecInfo: MediaCodecInfo): Boolean = false

    /** A decoder is built only where the view's surface is there to take
     *  its frames (with the two answers above, Media3's own rule). */
    public override fun shouldInitCodec(codecInfo: MediaCodecInfo): Boolean = super.shouldInitCodec(codecInfo)
}

/**
 * Media3's renderers with the video renderer swapped for a
 * [SurfaceFirstVideoRenderer] of the same settings: the factory's codec
 * adapter factory, codec selector, decoder fallback and joining time, and
 * Media3's count of dropped frames between reports. The extension renderers
 * the factory's extension renderer mode adds stay as they are.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
open class SurfaceFirstRenderersFactory(context: Context) : DefaultRenderersFactory(context) {
    override fun buildVideoRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        allowedVideoJoiningTimeMs: Long,
        out: ArrayList<Renderer>,
    ) {
        val built = ArrayList<Renderer>()
        super.buildVideoRenderers(
            context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback,
            eventHandler, eventListener, allowedVideoJoiningTimeMs, built,
        )
        built.mapTo(out) { renderer ->
            if (renderer.javaClass == MediaCodecVideoRenderer::class.java) {
                SurfaceFirstVideoRenderer(
                    context,
                    codecAdapterFactory,
                    mediaCodecSelector,
                    allowedVideoJoiningTimeMs,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY,
                )
            } else {
                renderer
            }
        }
    }
}
