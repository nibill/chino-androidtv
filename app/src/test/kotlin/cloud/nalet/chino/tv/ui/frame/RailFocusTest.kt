package cloud.nalet.chino.tv.ui.frame

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.theme.ChinoSurface
import cloud.nalet.chino.tv.ui.theme.ChinoSurfaceHi
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.holdsFocus
import cloud.nalet.chino.tv.ui.theme.rememberHeldFocus
import cloud.nalet.chino.tv.ui.theme.tvDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.C7: the rail's focus, in a frame with a page of two rows of three cards.
 * The rail is open exactly while one of its items has the focus: after every
 * key one thing has the focus, and the rail is open if and only if that
 * thing is in it. Left opens it onto the current item; Up and Down move in
 * it; Right and Back close it, back to the page item that had the focus;
 * OK acts once however long it is held.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class RailFocusTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, 0L, 0L)
    private val railNames = listOf(
        "Alex Urban", "search", "home", "movies", "shows", "watchlist", "zap", "more", "notifications", "settings",
    )

    private var current by mutableStateOf<RailItem?>(RailItem.Movies)
    private var bell by mutableStateOf<RailBell?>(RailBell(0))
    private var more by mutableStateOf(true)
    private var loaded by mutableStateOf(true)
    private var rowOneDrawn by mutableStateOf(0)

    private val first = FocusRequester()
    private val railHold = FocusRequester()
    private val opened = mutableListOf<RailItem>()
    private val clicks = mutableMapOf<String, Int>()
    private var screenBacks = 0

    /** Whether a screen lies behind this one, so the screen's Back goes
     *  there; without one, Back leaves the app. */
    private var behind by mutableStateOf(true)

    /** A layer up over the frame: two buttons one above the other at the
     *  screen's left, over the rail, so the page lies right of them and the
     *  rail left - its first with the focus where it [takesFocus]; its Back
     *  closes it, the focus back on the page's first card. */
    private var layerUp by mutableStateOf(false)
    private var takesFocus = true
    private var layerBacks = 0

    /** The frame and its fake page. The screen gives its first card the
     *  focus once it is drawn, or holds it on the rail until then - only
     *  while the person hasn't moved it. */
    private fun show(loaded: Boolean = true) {
        this.loaded = loaded
        compose.setContent {
            ChinoTvTheme {
                Remote()
                val held = rememberHeldFocus()
                RailFrame(
                    current = current,
                    account = alex,
                    bell = bell,
                    moreShown = more,
                    onItem = { opened += it },
                    modifier = Modifier.background(ChinoSurface).holdsFocus(held),
                    railFocus = railHold,
                    pageFirst = first,
                    overlay = {
                        if (layerUp) {
                            val button = androidx.compose.runtime.remember { FocusRequester() }
                            BackHandler {
                                layerBacks++
                                layerUp = false
                                first.requestFocus()
                            }
                            LaunchedEffect(Unit) { if (takesFocus) button.requestFocus() }
                            Column(modifier = Modifier.padding(start = tvDp(8f), top = tvDp(400f))) {
                                for (name in listOf("layer one", "layer two")) {
                                    Box(
                                        modifier = Modifier
                                            .size(tvDp(120f), tvDp(80f))
                                            .then(if (name == "layer one") Modifier.focusRequester(button) else Modifier)
                                            .background(ChinoSurfaceHi)
                                            .clickable {}
                                            .semantics { contentDescription = name },
                                    )
                                }
                            }
                        }
                    },
                ) {
                    if (this@RailFocusTest.loaded) {
                        // The cards beside the rail's middle, so the rail
                        // lies above and below them as well as left; the
                        // second row's top in the rail's space between zap
                        // and more.
                        Column(modifier = Modifier.padding(top = tvDp(255f)), verticalArrangement = Arrangement.spacedBy(tvDp(24f))) {
                            CardRow(0)
                            key(rowOneDrawn) { CardRow(1) }
                        }
                    }
                    BackHandler(enabled = behind) { screenBacks++ }
                    val ready = this@RailFocusTest.loaded
                    LaunchedEffect(ready) {
                        if (ready) held.give(first) else held.put(railHold)
                    }
                }
            }
        }
        settle()
        check()
    }

    /** A TV's remote: the keyboard's input mode, as on a TV. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }

    @Composable
    private fun CardRow(row: Int) {
        Row(horizontalArrangement = Arrangement.spacedBy(tvDp(24f))) {
            for (col in 0..2) {
                val name = "row $row card $col"
                Box(
                    modifier = Modifier
                        .size(tvDp(120f), tvDp(80f))
                        .then(if (row == 0 && col == 0) Modifier.focusRequester(first) else Modifier)
                        .background(ChinoSurfaceHi)
                        .clickable { clicks[name] = (clicks[name] ?: 0) + 1 }
                        .semantics { contentDescription = name },
                )
            }
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
    }

    private fun send(action: Int, code: Int, repeat: Int = 0) {
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, repeat)) }
        settle()
        check()
    }

    /** A press and its release. */
    private fun press(code: Int) {
        send(NativeKeyEvent.ACTION_DOWN, code)
        send(NativeKeyEvent.ACTION_UP, code)
    }

    /** A key held: its press, [repeats] repeats, its release. */
    private fun hold(code: Int, repeats: Int, afterEach: (Int) -> Unit = {}) {
        send(NativeKeyEvent.ACTION_DOWN, code)
        afterEach(0)
        for (r in 1..repeats) {
            send(NativeKeyEvent.ACTION_DOWN, code, r)
            afterEach(r)
        }
        send(NativeKeyEvent.ACTION_UP, code)
    }

    /** What has the focus, by its name: exactly one thing. */
    private fun focused(): String {
        val nodes = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes()
        val names = nodes.map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.single() ?: "?" }
        assertEquals("exactly one thing has the focus: $names", 1, names.size)
        return names.single()
    }

    private fun panelWidth(): Float = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        .fetchSemanticsNode().boundsInRoot.width

    private fun railOpen(): Boolean = panelWidth() > 300f

    /** After every key: one thing has the focus, and the rail is open if and
     *  only if it is in the rail. */
    private fun check() {
        val at = focused()
        val inRail = railNames.any { at == it || at.startsWith("$it,") }
        assertEquals("the rail is open exactly while it has the focus (on $at)", inRail, railOpen())
    }

    private fun assertFocus(expected: String) = assertEquals(expected, focused())

    @Test
    fun `2_C7 arriving at a screen nothing in the rail has the focus and the rail is closed`() {
        show()
        assertFocus("row 0 card 0")
        assertEquals(208f, panelWidth(), 1f)
    }

    @Test
    fun `2_C7 Left from the page's first column opens the rail onto the current item`() {
        show()
        for (item in listOf(RailItem.Search, RailItem.Home, RailItem.Movies, RailItem.Shows, RailItem.Watchlist, RailItem.More, RailItem.Notifications, RailItem.Settings)) {
            current = item
            settle()
            press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
            assertFocus(item.name.lowercase())
            assertEquals("open: 248 dp", 496f, panelWidth(), 1f)
            press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
            assertFocus("row 0 card 0")
        }
    }

    @Test
    fun `2_C7 with no item current Left opens the rail onto home`() {
        current = null
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("home")
    }

    @Test
    fun `2_C7 Up from the page's top row and Down from its last row stay on the page`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        assertFocus("row 0 card 0")
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertFocus("row 1 card 0")
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertFocus("row 1 card 0")
    }

    @Test
    fun `2_C7 a held Left's repeats stop at the first column with the rail closed, and the next fresh Left opens it`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("row 0 card 2")
        val seen = mutableListOf<String>()
        hold(NativeKeyEvent.KEYCODE_DPAD_LEFT, repeats = 5) { seen += focused() }
        assertEquals(listOf("row 0 card 1", "row 0 card 0", "row 0 card 0", "row 0 card 0", "row 0 card 0", "row 0 card 0"), seen)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
    }

    @Test
    fun `2_C7 in the open rail Up and Down move one row and stop at its ends, and Left stays`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        val up = mutableListOf<String>()
        repeat(5) {
            press(NativeKeyEvent.KEYCODE_DPAD_UP)
            up += focused()
        }
        assertEquals(listOf("home", "search", "Alex Urban", "Alex Urban", "Alex Urban"), up)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("Alex Urban")
        // A held Down of 12 repeats from the avatar: one row each, to settings.
        val down = mutableListOf<String>()
        hold(NativeKeyEvent.KEYCODE_DPAD_DOWN, repeats = 12) { down += focused() }
        assertEquals(
            listOf("search", "home", "movies", "shows", "watchlist", "zap", "more", "notifications") + List(5) { "settings" },
            down,
        )
    }

    @Test
    fun `2_C7 Right closes the rail, back on the page item that had the focus`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        assertFocus("home")
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("row 1 card 0")
    }

    @Test
    fun `2_C7 where that item is gone, Right goes to the screen's first focus`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
        // The row is read again and drawn anew while the rail is open.
        rowOneDrawn++
        settle()
        check()
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("row 0 card 0")
    }

    @Test
    fun `2_C7 Back closes the rail and does nothing else, and with the rail closed it is the screen's`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_BACK)
        assertFocus("row 0 card 0")
        assertEquals("the screen's Back not done", 0, screenBacks)
        press(NativeKeyEvent.KEYCODE_BACK)
        assertEquals("on the page Back is the screen's", 1, screenBacks)
    }

    @Test
    fun `2_C7 a layer with the focus - no arrow leaves it, the rail stays closed, Back is the layer's`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        layerUp = true
        settle()
        assertFocus("layer one")
        for (code in listOf(NativeKeyEvent.KEYCODE_DPAD_LEFT, NativeKeyEvent.KEYCODE_DPAD_UP, NativeKeyEvent.KEYCODE_DPAD_RIGHT)) {
            press(code)
            assertFocus("layer one")
        }
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertFocus("layer two")
        for (code in listOf(NativeKeyEvent.KEYCODE_DPAD_DOWN, NativeKeyEvent.KEYCODE_DPAD_RIGHT)) {
            press(code)
            assertFocus("layer two")
        }
        // A held Left: its repeats neither.
        hold(NativeKeyEvent.KEYCODE_DPAD_LEFT, repeats = 3)
        assertFocus("layer two")
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        assertFocus("layer one")
        assertEquals("the rail stays closed", 208f, panelWidth(), 1f)
        press(NativeKeyEvent.KEYCODE_BACK)
        assertEquals("Back is the layer's", 1, layerBacks)
        assertEquals(0, screenBacks)
        assertFocus("row 0 card 0")
    }

    @Test
    fun `2_C7 a screen asking the rail for the focus while a layer has it - the focus stays in the layer, the rail closed`() {
        show()
        layerUp = true
        settle()
        assertFocus("layer one")
        compose.runOnUiThread { railHold.requestFocus() }
        settle()
        check()
        assertFocus("layer one")
        assertEquals(208f, panelWidth(), 1f)
    }

    @Test
    fun `2_C7 a layer that comes up while the rail has the focus - Back is the layer's, never the page's under it`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
        // A layer that takes no focus itself.
        takesFocus = false
        layerUp = true
        settle()
        assertFocus("movies")
        press(NativeKeyEvent.KEYCODE_BACK)
        assertEquals("the layer's Back, once", 1, layerBacks)
        assertEquals("not the screen's", 0, screenBacks)
        assertEquals("the layer closed", false, layerUp)
        assertFocus("row 0 card 0")
        assertEquals(208f, panelWidth(), 1f)
    }

    @Test
    fun `2_C7 after Right or Back closed the rail its held repeats do nothing`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        val right = mutableListOf<String>()
        hold(NativeKeyEvent.KEYCODE_DPAD_RIGHT, repeats = 3) { right += focused() }
        assertEquals(List(4) { "row 0 card 0" }, right)
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("row 0 card 1")
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
        hold(NativeKeyEvent.KEYCODE_BACK, repeats = 3)
        assertFocus("row 0 card 0")
        assertEquals("a held Back closes the rail and nothing else", 0, screenBacks)
    }

    @Test
    fun `2_C7 a held OK calls the item once`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertFocus("watchlist")
        hold(NativeKeyEvent.KEYCODE_DPAD_CENTER, repeats = 5)
        assertEquals(listOf(RailItem.Watchlist), opened)
        hold(NativeKeyEvent.KEYCODE_ENTER, repeats = 5)
        assertEquals(listOf(RailItem.Watchlist, RailItem.Watchlist), opened)
        repeat(5) { press(NativeKeyEvent.KEYCODE_DPAD_UP) }
        assertFocus("Alex Urban")
        hold(NativeKeyEvent.KEYCODE_DPAD_CENTER, repeats = 5)
        assertEquals(listOf(RailItem.Watchlist, RailItem.Watchlist, RailItem.Avatar), opened)
    }

    @Test
    fun `2_C7 OK on the current item starts the view at its first focus, and its repeats and release press nothing there`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
        hold(NativeKeyEvent.KEYCODE_DPAD_CENTER, repeats = 5)
        assertEquals(listOf(RailItem.Movies), opened)
        assertFocus("row 0 card 0")
        assertEquals("the page's first card not pressed", emptyMap<String, Int>(), clicks)
        // A fresh OK there is the card's.
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(mapOf("row 0 card 0" to 1), clicks)
    }

    @Test
    fun `2_C7 an item that goes while it has the focus hands it to the one below, and the rail stays open`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        repeat(4) { press(NativeKeyEvent.KEYCODE_DPAD_DOWN) }
        assertFocus("more")
        more = false
        settle()
        check()
        assertFocus("notifications")
        bell = null
        settle()
        check()
        assertFocus("settings")
        assertTrue("open", railOpen())
    }

    @Test
    fun `2_C7 a screen with nothing to focus yet holds the focus on the rail, which opens, and takes it back when drawn`() {
        show(loaded = false)
        assertFocus("movies")
        loaded = true
        settle()
        check()
        assertFocus("row 0 card 0")
    }

    /** The keys as the view hierarchy takes them, before the activity
     *  would: true where the app's own views took the key. A Back they don't
     *  take goes on to the activity, which leaves the app. */
    private fun taken(action: Int, code: Int): Boolean {
        var took = false
        compose.runOnUiThread { took = compose.activity.window.superDispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, 0)) }
        settle()
        check()
        return took
    }

    @Test
    fun `2_C7 while the page has nothing to take the focus Right leaves the rail open`() {
        show(loaded = false)
        assertFocus("movies")
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("movies")
        assertTrue("open", railOpen())
    }

    @Test
    fun `2_C7 a loading home with nothing behind it - Back in the rail leaves neither the rail nor the app`() {
        current = RailItem.Home
        behind = false
        show(loaded = false)
        assertFocus("home")
        assertTrue("Back down taken in the app", taken(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_BACK))
        assertTrue("Back up taken in the app", taken(NativeKeyEvent.ACTION_UP, NativeKeyEvent.KEYCODE_BACK))
        // The same through the activity: it isn't left.
        press(NativeKeyEvent.KEYCODE_BACK)
        assertTrue("the app is not left", !compose.activity.isFinishing)
        assertFocus("home")
        assertTrue("the rail stays open", railOpen())
    }

    @Test
    fun `2_C7 a loading screen with one behind it - Back in the rail is the screen's Back, once`() {
        show(loaded = false)
        assertFocus("movies")
        press(NativeKeyEvent.KEYCODE_BACK)
        assertEquals("the screen's Back, once", 1, screenBacks)
        // Drawn, the page takes the focus; opened again, Back only closes the rail.
        loaded = true
        settle()
        check()
        assertFocus("row 0 card 0")
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_BACK)
        assertFocus("row 0 card 0")
        assertEquals("Back only closed the rail", 1, screenBacks)
    }

    @Test
    fun `2_C7 a focus the person moved in the rail while the page loads stays there`() {
        show(loaded = false)
        assertFocus("movies")
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertFocus("shows")
        loaded = true
        settle()
        check()
        assertFocus("shows")
        // Right closes it, onto the screen's first focus.
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertFocus("row 0 card 0")
    }

    @Test
    fun `2_C7 something has the focus in every frame, as the rail opens, closes and loses the item with the focus`() {
        show()
        compose.mainClock.autoAdvance = false
        // Frame by frame: one thing has the focus in each, [before] until
        // the change is drawn and [expected] from then on.
        fun frames(expected: String, before: String? = null, openAll: Boolean = false): List<String> {
            val seen = mutableListOf<String>()
            repeat(12) {
                compose.mainClock.advanceTimeByFrame()
                seen += focused()
                if (openAll) assertEquals("the rail stays open in every frame", 496f, panelWidth(), 1f)
            }
            val after = seen.dropWhile { it == before }
            assertTrue("$seen", after.size >= 10 && after.all { it == expected })
            return seen
        }
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_LEFT)) }
        frames("movies")
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_UP, NativeKeyEvent.KEYCODE_DPAD_LEFT)) }
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_RIGHT)) }
        frames("row 0 card 0")
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_UP, NativeKeyEvent.KEYCODE_DPAD_RIGHT)) }
        compose.mainClock.autoAdvance = true
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        repeat(5) { press(NativeKeyEvent.KEYCODE_DPAD_DOWN) }
        assertFocus("notifications")
        compose.mainClock.autoAdvance = false
        bell = null
        frames("settings", before = "notifications", openAll = true)
        compose.mainClock.autoAdvance = true
        settle()
        check()
    }

    @Test
    fun `2_C7 TvFrame draws this rail, gives the page its first focus, and its items lead where the screen says`() {
        val nav = quietNav(onWatchlist = { opened += RailItem.Watchlist })
        compose.setContent {
            ChinoTvTheme {
                Remote()
                TvFrame(current = RailItem.Movies, nav = nav, activeAccount = alex, held = rememberHeldFocus(), pageFocus = first) {
                    CardRow(0)
                }
            }
        }
        settle()
        check()
        assertFocus("row 0 card 0")
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertFocus("movies")
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(RailItem.Watchlist), opened)
    }
}
