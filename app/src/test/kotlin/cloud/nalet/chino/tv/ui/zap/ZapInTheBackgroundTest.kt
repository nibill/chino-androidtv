package cloud.nalet.chino.tv.ui.zap

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.lifecycle.Lifecycle
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import cloud.nalet.chino.tv.data.LocalServer
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.TelemetryBatch
import cloud.nalet.chino.tv.data.api.TelemetryEvent
import cloud.nalet.chino.tv.data.auth.ActiveChoice
import cloud.nalet.chino.tv.data.auth.StreamTokenManager
import cloud.nalet.chino.tv.data.model.Item
import cloud.nalet.chino.tv.data.model.ItemsPage
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.random.Random

/**
 * The remote's Home key while Zap plays (issue 28): Zap's player pauses as
 * the activity stops, as a title's player does, and is still paused when
 * the person comes back; a Zap, or a channel, that comes while the app is in
 * the background does not start; and back in front, the channel the person
 * turns to plays, as it always has. Zap keeps the screen on only while it
 * plays, so a paused Zap lets the TV's screen saver start (issue 35). Zap is the app's own screen with its own
 * ExoPlayer, the activity the test's, driven through its stop and its start
 * again; the server holds every request, so nothing a channel asks for is
 * answered while the test runs and no channel ends or fails by itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
@OptIn(ExperimentalTestApi::class)
class ZapInTheBackgroundTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val held = CountDownLatch(1)
    private val server = LocalServer { _, _ -> held.await(); null }

    @After
    fun stop() {
        held.countDown()
        server.stop()
    }

    /** chino-api with three titles to zap through, and nothing else. */
    private val api = java.lang.reflect.Proxy.newProxyInstance(
        ChinoApi::class.java.classLoader, arrayOf(ChinoApi::class.java),
    ) { _, method, args ->
        when (method.name) {
            "listItems" -> ItemsPage(
                listOf("Harbour Light", "Paper Station", "Quiet Orchard").mapIndexed { i, title ->
                    Item(id = "z$i", title = title, kind = "movie", year = 2010 + i, durationMs = 5_400_000)
                },
            )
            "postTelemetry" -> {
                events += (args[0] as TelemetryBatch).events
                Unit
            }
            "hashCode" -> 0
            "equals" -> false
            "toString" -> "the server"
            else -> throw IllegalStateException("not asked here")
        }
    } as ChinoApi

    private lateinit var viewModel: ZapViewModel

    /** What Zap sends of what was watched. */
    private val events = CopyOnWriteArrayList<TelemetryEvent>()

    /** The clock Zap measures a card's dwell by. */
    private var clock = 1_000_000L

    /** Zap opened, up to its first channel. */
    private fun zap() {
        viewModel = ZapViewModel(
            api = api,
            streamTokens = StreamTokenManager({ ActiveChoice("viewer", 0) }) { error("no token here") },
            telemetry = Telemetry(compose.activity) { api },
            baseUrl = server.origin,
            random = Random(28),
            now = { clock },
        )
        compose.setContent { ZapScreen(viewModel = viewModel, onExpand = { _, _ -> }, onHome = {}) }
        // Zap reads off the main thread and is handed back to it: under
        // Robolectric what comes back runs only when the main thread is
        // idled, and waiting alone doesn't.
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.state.value is ZapUiState.Active
        }
        compose.waitForIdle()
    }

    /** The view Zap shows its channels in. */
    private fun zapView(): PlayerView {
        fun find(view: View): PlayerView? = view as? PlayerView
            ?: (view as? ViewGroup)?.let { group -> (0 until group.childCount).firstNotNullOfOrNull { find(group.getChildAt(it)) } }
        return compose.runOnIdle { checkNotNull(find(compose.activity.window.decorView)) { "no channel up" } }
    }

    /** The player Zap plays its channels in. */
    private fun zapPlayer(): Player = compose.runOnIdle { checkNotNull(zapView().player) { "no channel up" } }

    /** Whether Zap keeps the screen on: the TV's screen saver stays away. */
    private fun keepsTheScreenOn(): Boolean = compose.runOnIdle { zapView().keepScreenOn }

    /** The channel the player is on: the title its master is of. */
    private fun Player.channel(): String =
        compose.runOnIdle { checkNotNull(currentMediaItem?.localConfiguration?.uri?.path) { "no channel" } }

    /** The remote's Home key: the launcher comes over the app, whose activity stops. */
    private fun home() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.waitForIdle()
    }

    /** The app opened again: its activity in front once more. */
    private fun openedAgain() {
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    private fun press(key: Key) {
        compose.onRoot().performKeyInput { pressKey(key) }
        compose.waitForIdle()
    }

    @Test
    fun `issue 70 Zap's player starts its video decoder on the view's surface alone`() {
        zap()
        val player = zapPlayer() as androidx.media3.exoplayer.ExoPlayer
        val videos = compose.runOnIdle {
            (0 until player.rendererCount).filter { player.getRendererType(it) == androidx.media3.common.C.TRACK_TYPE_VIDEO }
                .map { player.getRenderer(it) }
        }
        assertTrue(videos.any { it is cloud.nalet.chino.tv.ui.player.SurfaceFirstVideoRenderer })
        assertFalse(videos.any { it.javaClass == androidx.media3.exoplayer.video.MediaCodecVideoRenderer::class.java })
    }

    @Test
    fun `issue 28 the Home key while Zap plays leaves its player paused, and still paused when the person comes back`() {
        zap()
        val player = zapPlayer()
        assertTrue("plays", compose.runOnIdle { player.playWhenReady })

        home()
        assertFalse("paused", compose.runOnIdle { player.playWhenReady })

        openedAgain()
        assertFalse("still paused", compose.runOnIdle { player.playWhenReady })
    }

    @Test
    fun `issue 28 a Zap opened while the app is in the background does not start, nor does its first channel`() {
        home()
        zap()
        val player = zapPlayer()
        assertTrue("its first channel is up", player.channel().endsWith("/play/master.m3u8"))
        assertFalse("paused as it comes", compose.runOnIdle { player.playWhenReady })

        openedAgain()
        assertFalse("still paused", compose.runOnIdle { player.playWhenReady })
    }

    @Test
    fun `issue 28 a channel that comes by itself while the app is in the background does not start`() {
        zap()
        val player = zapPlayer()
        val first = player.channel()
        home()

        // A dead channel skipped, as the player's error does it.
        compose.runOnIdle { viewModel.zapNext() }
        compose.waitForIdle()

        assertNotEquals("the next channel is up", first, player.channel())
        assertFalse("and paused", compose.runOnIdle { player.playWhenReady })
        openedAgain()
        assertFalse("still paused", compose.runOnIdle { player.playWhenReady })
    }

    @Test
    fun `issue 28 back from the background, the channel the person turns to plays`() {
        zap()
        val player = zapPlayer()
        val first = player.channel()
        home()
        openedAgain()

        press(Key.DirectionDown)

        val next = player.channel()
        assertNotEquals("the next channel is up", first, next)
        assertTrue("and plays", compose.runOnIdle { player.playWhenReady })

        // Paused again, CH- goes back a channel, and that one plays too.
        home()
        openedAgain()
        press(Key.ChannelDown)
        assertTrue("back on the first channel", player.channel() == first)
        assertTrue("and it plays", compose.runOnIdle { player.playWhenReady })
    }

    @Test
    fun `issue 34 a card's dwell counts while Zap is to play, not while it waits paused in the background and after`() {
        zap()
        // The channel loads - nothing is answered here - for 3 seconds.
        compose.runOnIdle { clock += 3_000 }
        home()
        compose.runOnIdle { clock += 60_000 }
        openedAgain()
        compose.runOnIdle { clock += 30_000 }
        press(Key.DirectionDown)
        compose.waitUntil(5_000) { events.any { it.kind.startsWith("zap_dwell") || it.kind.startsWith("zap_skip") } }
        val dwell = events.single { it.kind.startsWith("zap_dwell") || it.kind.startsWith("zap_skip") }
        assertEquals("zap_skip" to "3000", dwell.kind to dwell.payload["dwell_ms"])
    }

    @Test
    fun `issue 35 Zap keeps the screen on while it plays, and not while it waits paused`() {
        zap()
        assertTrue("plays: the screen is kept on", keepsTheScreenOn())

        home()
        assertFalse("paused in the background", keepsTheScreenOn())

        openedAgain()
        assertFalse("still paused: the screen saver may start", keepsTheScreenOn())

        // The person turns the channel: it plays, and the screen is kept on.
        press(Key.DirectionDown)
        assertTrue("plays again", keepsTheScreenOn())
    }

    @Test
    fun `issue 35 a Zap opened while the app is in the background keeps the screen on only once it plays`() {
        home()
        zap()
        assertFalse("paused as it comes", keepsTheScreenOn())
        openedAgain()
        assertFalse("still paused", keepsTheScreenOn())
    }
}
