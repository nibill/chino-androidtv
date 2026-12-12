package cloud.nalet.chino.tv.ui.zap

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.TelemetryBatch
import cloud.nalet.chino.tv.data.api.TelemetryEvent
import cloud.nalet.chino.tv.data.auth.ActiveChoice
import cloud.nalet.chino.tv.data.auth.StreamTokenManager
import cloud.nalet.chino.tv.data.model.Item
import cloud.nalet.chino.tv.data.model.ItemsPage
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random

/**
 * Issue 34: how long a card of Zap was watched, as Zap reports it and learns
 * from it, is the time its player played with the app in front - not the
 * time the app was in the background (the remote's Home key), nor the time
 * Zap waited paused after the person came back (issue 28), nor a channel
 * loading. The player is the screen's; here the view model hears from it
 * what the screen's listener passes on, on a clock of the test's.
 */
@RunWith(RobolectricTestRunner::class)
class ZapDwellTest {
    private val events = CopyOnWriteArrayList<TelemetryEvent>()

    /** chino-api with three titles to zap through, recording each event. */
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

    private var clock = 1_000_000L

    private val zap = ZapViewModel(
        api = api,
        streamTokens = StreamTokenManager({ ActiveChoice("viewer", 0) }) { error("no token here") },
        telemetry = Telemetry(ApplicationProvider.getApplicationContext()) { api },
        baseUrl = "https://media.example.org/api",
        random = Random(34),
        now = { clock },
    )

    private fun until(what: String, done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!done()) {
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("waited for $what", System.currentTimeMillis() < deadline)
            Thread.sleep(10)
        }
    }

    /** The one dwell Zap reported, of kind and length. */
    private fun dwell(): Pair<String, String?> {
        until("the dwell") { events.any { it.kind.startsWith("zap_dwell") || it.kind.startsWith("zap_skip") } }
        val dwell = events.single { it.kind.startsWith("zap_dwell") || it.kind.startsWith("zap_skip") }
        return dwell.kind to dwell.payload["dwell_ms"]
    }

    private fun upToTheFirstCard() = until("the first card") { zap.state.value is ZapUiState.Active }

    @Test
    fun `issue 34 a card's dwell leaves out the time in the background and paused after it`() {
        upToTheFirstCard()
        // The channel loads, then plays for 3 seconds.
        clock += 1_500
        zap.onPlaying(true)
        clock += 3_000
        // Home: the player pauses as the app goes to the background, for a
        // minute; back, Zap waits paused for half a minute.
        zap.onPlaying(false)
        clock += 90_000
        // Played again for 2 seconds, then paused for 20.
        zap.onPlaying(true)
        clock += 2_000
        zap.onPlaying(false)
        clock += 20_000
        zap.zapNext()
        assertEquals("zap_skip" to "5000", dwell())
    }

    @Test
    fun `issue 34 a card that plays on until the person zaps counts up to the zap`() {
        upToTheFirstCard()
        zap.onPlaying(true)
        clock += 9_000
        zap.zapNext()
        assertEquals("zap_dwell" to "9000", dwell())
    }
}
