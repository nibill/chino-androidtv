package cloud.nalet.chino.tv.ui.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val SEGMENT = "http://127.0.0.1:9/v1/items/t1/play/seg_00042.m4s?stream=old"
private const val PLAYLIST = "http://127.0.0.1:9/v1/items/t1/play/v0.m3u8?stream=old"
private const val MASTER = "http://127.0.0.1:9/v1/items/t1/play/master.m3u8?stream=old"

/** The failed fetch [status] of [url], as Media3's HTTP data source throws it. */
internal fun refusedFetch(status: Int, url: String) = HttpDataSource.InvalidResponseCodeException(
    status, "x", null, emptyMap(), DataSpec(Uri.parse(url)), ByteArray(0),
)

/** A player error for the failed fetch [status] of [url], as a player gives it. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun playerError(status: Int, url: String = SEGMENT): PlaybackException =
    ExoPlaybackException.createForSource(refusedFetch(status, url), PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)

/**
 * Issue 63, between Media3 and the view model: a refused stream token is not
 * asked for again by the player's loader, and what the player screen does
 * with a player error - the status and whether it played, handed to the
 * recovery; the automatic report; the error page - and how it starts a
 * rebuilt player.
 */
@RunWith(RobolectricTestRunner::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerErrorsTest {
    private fun retryDelay(status: Int, url: String, errorCount: Int): Long {
        val spec = DataSpec(Uri.parse(url))
        return StreamLoadErrorPolicy().getRetryDelayMsFor(
            LoadErrorHandlingPolicy.LoadErrorInfo(
                LoadEventInfo(1L, spec, 0L), MediaLoadData(C.DATA_TYPE_MEDIA), refusedFetch(status, url), errorCount,
            ),
        )
    }

    @Test
    fun `a 401 is never fetched again with the refused token, on a segment, a playlist or a master`() {
        for (url in listOf(SEGMENT, PLAYLIST, MASTER)) {
            for (count in 1..3) assertEquals("$url $count", C.TIME_UNSET, retryDelay(401, url, count))
        }
    }

    @Test
    fun `a 404 on a segment still backs off, and one on a master still fails at once`() {
        assertEquals(500L, retryDelay(404, SEGMENT, 1))
        assertEquals(1_500L, retryDelay(404, SEGMENT, 2))
        assertEquals(C.TIME_UNSET, retryDelay(404, MASTER, 1))
    }

    @Test
    fun `another failed fetch is still retried`() {
        assertNotEquals(C.TIME_UNSET, retryDelay(502, SEGMENT, 1))
    }

    @Test
    fun `a 401 hands the recovery its status and whether the play was playing`() {
        val paused = readPlayerError(playerError(401), playWhenReady = false)
        assertEquals(401, paused.httpStatus)
        assertFalse(paused.playing)
        assertFalse(paused.manifestMissing)
        assertEquals(SEGMENT, paused.failedUrl)
        assertTrue(readPlayerError(playerError(401), playWhenReady = true).playing)
    }

    @Test
    fun `a 404 on a master is a title with nothing to stream, one on a segment is not`() {
        assertTrue(readPlayerError(playerError(404, MASTER), playWhenReady = true).manifestMissing)
        assertFalse(readPlayerError(playerError(404, SEGMENT), playWhenReady = true).manifestMissing)
    }

    @Test
    fun `a 502 is read with its status`() {
        val reading = readPlayerError(playerError(502), playWhenReady = true)
        assertEquals(502, reading.httpStatus)
        assertFalse(reading.manifestMissing)
    }

    @Test
    fun `a token signed anew files no report and puts up no error page`() {
        val error = playerError(401)
        val steps = playerErrorSteps(error, readPlayerError(error, true), Recovery.SignAnew)
        assertFalse(steps.fileReport)
        assertFalse(steps.prepareInPlace)
        assertNull(steps.stop)
    }

    @Test
    fun `a 401 that ends the play files a report and hands its status to the error page`() {
        val error = playerError(401)
        val steps = playerErrorSteps(error, readPlayerError(error, true), Recovery.GiveUp)
        assertTrue(steps.fileReport)
        assertEquals(401, steps.stop?.httpStatus)
        assertEquals(SEGMENT, steps.stop?.failedUrl)
        assertEquals("ERROR_CODE_IO_BAD_HTTP_STATUS", steps.stop?.code)
    }

    @Test
    fun `a master missing ends the play with its status, and a 502 tried in place files a report`() {
        val missing = playerError(404, MASTER)
        assertEquals(404, playerErrorSteps(missing, readPlayerError(missing, true), Recovery.GiveUp).stop?.httpStatus)
        val failed = playerError(502)
        val retried = playerErrorSteps(failed, readPlayerError(failed, true), Recovery.RetryInPlace)
        assertTrue(retried.fileReport)
        assertTrue(retried.prepareInPlace)
        assertNull(retried.stop)
        val steppedDown = playerErrorSteps(failed, readPlayerError(failed, true), Recovery.StepDown("medium"))
        assertTrue(steppedDown.fileReport)
        assertNull(steppedDown.stop)
    }

    private fun ready(startPaused: Boolean) = PlayerUiState.Ready(
        masterUrl = MASTER,
        title = "A title",
        resumePositionSec = 2_400,
        segments = emptyList(),
        sidecarSubtitles = emptyList(),
        parentSeriesId = null,
        playInfo = null,
        currentQuality = "high",
        reloadKey = 0,
        startPaused = startPaused,
    )

    @Test
    fun `a rebuild of a paused play is started paused, where it stood`() {
        val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        try {
            startPlayer(player, MediaItem.fromUri(MASTER), ready(startPaused = true))
            assertFalse(player.playWhenReady)
            assertEquals(2_400_000L, player.currentPosition)
        } finally {
            player.release()
        }
    }

    @Test
    fun `any other play is started playing`() {
        val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        try {
            startPlayer(player, MediaItem.fromUri(MASTER), ready(startPaused = false))
            assertTrue(player.playWhenReady)
        } finally {
            player.release()
        }
    }
}
