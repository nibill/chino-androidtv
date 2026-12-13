package cloud.nalet.chino.tv.ui.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.input.key.KeyEvent
import android.view.KeyEvent as NativeKeyEvent
import androidx.compose.ui.test.pressKey
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.theme.ChinoAccent
import cloud.nalet.chino.tv.ui.theme.ChinoBg
import cloud.nalet.chino.tv.ui.theme.ChinoBorder
import cloud.nalet.chino.tv.ui.theme.ChinoFg
import cloud.nalet.chino.tv.ui.theme.ChinoFocusRing
import cloud.nalet.chino.tv.ui.theme.ChinoMuted
import cloud.nalet.chino.tv.ui.theme.ChinoPanel
import cloud.nalet.chino.tv.ui.theme.ChinoSurface
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.tvDp
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.fetchImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * 2.C7, 15.C7, 2.C9: the TV's rail as figures 2.11 and 2.12 draw it, on a
 * 1920 × 1080 screen (the TV's 960 × 540 dp): closed, a column of icons
 * 104 dp wide with the current item's blue bar; open, 248 dp with each
 * item's name, wider for a longer one, to 320 dp; the items in their order,
 * more and the bell only while they are offered, the bell's count; what a
 * screen reader hears of each; OK on an item. The rail is drawn alone here:
 * no screen has it yet.
 *
 * The golden images may differ in 0.5 % of the screen, more than a bar, a
 * badge or a colour covers, so what each test is named for is checked in the
 * rail's own pixels: the colour drawn at a place, measured from the items'
 * bounds.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class RailTest {
    @get:Rule val compose = createComposeRule()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, 0L, 0L)
    private val focus = RailItem.entries.associateWith { FocusRequester() }
    private val pressed = mutableListOf<RailItem>()

    private var current by mutableStateOf<RailItem?>(RailItem.Movies)
    private var open by mutableStateOf(false)
    private var bell by mutableStateOf<RailBell?>(RailBell(2))
    private var more by mutableStateOf(false)
    private var account by mutableStateOf<Account?>(alex)
    private var page by mutableStateOf(ChinoSurface)
    private var started = false
    private var view: android.view.View? = null

    private fun show(
        current: RailItem? = RailItem.Movies,
        open: Boolean = false,
        bell: RailBell? = RailBell(2),
        more: Boolean = false,
        account: Account? = alex,
        focused: RailItem? = null,
        page: Color = ChinoSurface,
    ) {
        this.current = current
        this.open = open
        this.bell = bell
        this.more = more
        this.account = account
        this.page = page
        if (!started) {
            started = true
            compose.setContent {
                view = LocalView.current
                ChinoTvTheme {
                    Page {
                        TvRail(
                            current = this.current,
                            open = this.open,
                            account = this.account,
                            bell = this.bell,
                            moreShown = this.more,
                            onItem = { pressed += it },
                            item = { Modifier.focusRequester(focus.getValue(it)) },
                        )
                    }
                }
            }
        }
        // The panel opens and closes in 150 ms.
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        if (focused != null) {
            compose.runOnIdle { focus.getValue(focused).requestFocus() }
            // The focus settles in 150 ms.
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
        }
    }

    /** The page behind the rail, in its colour. */
    @Composable
    private fun Page(content: @Composable () -> Unit) {
        Box(modifier = Modifier.fillMaxSize().background(page)) { content() }
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)

    /** The screen as drawn, 1920 × 1080 px. */
    private fun picture(): Drawn = Drawn(compose.runOnIdle { view!!.fetchImage(RoborazziOptions.RecordOptions())!! })

    /** A picture's pixels. */
    private class Drawn(val bitmap: android.graphics.Bitmap) {
        operator fun get(x: Float, y: Float): Color = Color(bitmap.getPixel(x.toInt(), y.toInt()))
    }

    /** The rail's items as a screen reader meets them, top to bottom. */
    private fun names(): List<String> = compose.onAllNodes(hasContentDescription("", substring = true))
        .fetchSemanticsNodes()
        .filter { SemanticsProperties.Role in it.config }
        .sortedBy { it.boundsInRoot.top }
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun node(name: String) = compose.onNode(hasContentDescription(name)).fetchSemanticsNode()

    /** An item's cell, its first 80 × 80 px, in px on the 1920 × 1080 screen. */
    private fun cell(name: String): Rect = node(name).boundsInRoot.let { Rect(it.left, it.top, it.left + 80f, it.bottom) }

    /** The width of the rail's panel, in px on the 1920 × 1080 screen. */
    private fun panelWidth(): Float = compose.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle),
    ).fetchSemanticsNode().boundsInRoot.width

    /** Every pixel inside [r]. */
    private fun Drawn.inside(r: Rect): List<Color> =
        (r.top.toInt() until r.bottom.toInt()).flatMap { y -> (r.left.toInt() until r.right.toInt()).map { x -> this[x.toFloat(), y.toFloat()] } }

    /** The brightest pixel inside [r]: a glyph's full colour. */
    private fun Drawn.brightest(r: Rect): Color = inside(r).maxBy { it.red + it.green + it.blue }

    private fun close(a: Color, b: Color, within: Int = 6): Boolean =
        abs(a.red - b.red) * 255 <= within && abs(a.green - b.green) * 255 <= within && abs(a.blue - b.blue) * 255 <= within

    private fun hex(c: Color) = "#%02X%02X%02X".format((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())

    private fun assertColour(what: String, expected: Color, actual: Color, within: Int = 6) =
        assertTrue("$what: ${hex(expected)} expected, ${hex(actual)} drawn", close(expected, actual, within))

    /** The 4-dp bar on a cell's left edge, half way down: 8 px wide. */
    private fun Drawn.bar(cell: Rect): Color = this[cell.left + 4f, cell.center.y]

    /** Where the bell's badge sits: the top right of its cell. */
    private fun badgeCorner(cell: Rect) = Rect(cell.left + 40f, cell.top, cell.right, cell.top + 40f)

    @Test
    fun `2_C7 the closed rail is 104 dp of icons with the current item's bar`() {
        show(current = RailItem.Movies)
        assertEquals("208 px", 208f, panelWidth(), 1f)
        val movies = node("movies").boundsInRoot
        assertEquals("the column 48 dp in", 96f, movies.left, 1f)
        assertEquals("an 80-px cell", 80f, movies.width, 1f)
        assertEquals(80f, movies.height, 1f)
        val drawn = picture()
        assertColour("the current item's bar", ChinoAccent, drawn.bar(cell("movies")))
        assertColour("the bar 4 dp wide, not more", ChinoAccent, drawn[cell("movies").left + 7f, cell("movies").center.y])
        assertFalse("past the bar's 4 dp", close(ChinoAccent, drawn[cell("movies").left + 10f, cell("movies").center.y]))
        for (other in listOf("home", "shows", "settings")) {
            assertFalse("no bar on $other", close(ChinoAccent, drawn.bar(cell(other))))
        }
        shot("tv_rail_closed")
    }

    @Test
    fun `2_C7 the open rail is 248 dp with the names, the current item focused`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Movies)
        assertEquals("496 px", 496f, panelWidth(), 1f)
        assertEquals("a row of 184 dp", 368f, node("movies").boundsInRoot.width, 8f)
        // The ring, inside the row's edge, takes the bar's place.
        assertColour("the ring in place of the bar", ChinoFocusRing, picture().bar(cell("movies")), within = 10)
        shot("tv_rail_open_current_focused")
    }

    @Test
    fun `2_C7 the open rail with another item focused keeps the current item's bar`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        val drawn = picture()
        assertColour("the current item keeps its bar", ChinoAccent, drawn.bar(cell("movies")))
        assertFalse("the focused row has its ring, not a bar", close(ChinoAccent, drawn.bar(cell("watchlist"))))
        shot("tv_rail_open_other_focused")
    }

    @Test
    fun `2_C7 the focused row's icon and name are in fg, the others' in fg-muted`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        val drawn = picture()
        fun icon(name: String) = cell(name).let { Rect(it.left + 20f, it.top + 20f, it.left + 60f, it.top + 60f) }
        fun label(name: String) = node(name).boundsInRoot.let { Rect(it.left + 88f, it.top + 16f, it.right - 16f, it.bottom - 16f) }
        assertColour("the focused row's icon", ChinoFg, drawn.brightest(icon("watchlist")))
        assertColour("the focused row's name", ChinoFg, drawn.brightest(label("watchlist")))
        assertColour("a row at rest, its icon", ChinoMuted, drawn.brightest(icon("shows")))
        assertColour("a row at rest, its name", ChinoMuted, drawn.brightest(label("shows")))
        assertColour("the current row's icon", ChinoFg, drawn.brightest(icon("movies")))
        assertColour("the current row's name", ChinoFg, drawn.brightest(label("movies")))
    }

    @Test
    fun `2_C7 the focused row grows from its left edge, its ring never past the 48-dp line`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        val drawn = picture()
        val y = cell("watchlist").center.y
        // The column's line is 96 px in; the ring lies inside the row's edge.
        assertColour("the ring at the row's left edge", ChinoFocusRing, drawn[98f, y], within = 10)
        assertColour("the panel left of the 48-dp line", ChinoPanel, drawn[93f, y], within = 2)
    }

    @Test
    fun `2_C7 the open panel is bg-2 with a border line at its right edge, the closed one lets the page through`() {
        show(current = RailItem.Movies, open = false, page = Color.White)
        val y = 540f
        // The canvas at 90 % over the page.
        val through = Color(
            red = ChinoBg.red * 0.9f + 0.1f,
            green = ChinoBg.green * 0.9f + 0.1f,
            blue = ChinoBg.blue * 0.9f + 0.1f,
        )
        val closed = picture()
        assertColour("the closed panel", through, closed[50f, y], within = 3)
        assertColour("the page past the closed panel", Color.White, closed[212f, y], within = 1)

        show(current = RailItem.Movies, open = true, page = Color.White)
        val edge = panelWidth()
        val opened = picture()
        assertColour("the open panel, bg-2", ChinoPanel, opened[50f, y], within = 1)
        assertColour("the open panel at its edge, bg-2", ChinoPanel, opened[edge - 8f, y], within = 1)
        assertColour("the 1-dp border line at its right edge", ChinoBorder, opened[edge - 1f, y], within = 3)
        assertColour("the page past the open panel", Color.White, opened[edge + 4f, y], within = 1)
    }

    @Test
    fun `2_C7 2_C9 the open rail with the avatar focused writes the account's name`() {
        show(current = RailItem.Home, open = true, focused = RailItem.Avatar)
        val avatar = node("Alex Urban").boundsInRoot
        val name = Rect(avatar.left + 88f, avatar.top + 8f, avatar.right - 16f, avatar.bottom - 8f)
        assertColour("the account's name in fg", ChinoFg, picture().brightest(name))
        shot("tv_rail_open_avatar_focused")
    }

    @Test
    fun `2_C7 2_C9 without an account the avatar's row is a person's icon named Account`() {
        show(open = true, account = null)
        assertEquals("Account", names().first())
        val row = node("Account").boundsInRoot
        val icon = Rect(row.left + 20f, row.top + 20f, row.left + 60f, row.top + 60f)
        assertColour("the icon, as an item's at rest", ChinoMuted, picture().brightest(icon))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `2_C7 OK on an item or on the avatar calls its action`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(listOf(RailItem.Watchlist), pressed)
        show(current = RailItem.Movies, open = true, focused = RailItem.Settings)
        compose.onRoot().performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        show(current = RailItem.Movies, open = true, focused = RailItem.Avatar)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(listOf(RailItem.Watchlist, RailItem.Settings, RailItem.Avatar), pressed)
    }

    @Test
    fun `2_C7 a held OK calls the item once`() {
        fun hold(code: Int) {
            compose.onRoot().performKeyPress(KeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_DOWN, code, 0)))
            for (r in 1..5) compose.onRoot().performKeyPress(KeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_DOWN, code, r)))
            compose.onRoot().performKeyPress(KeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_UP, code, 0)))
            compose.waitForIdle()
        }
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        hold(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(RailItem.Watchlist), pressed)
        hold(NativeKeyEvent.KEYCODE_ENTER)
        assertEquals(listOf(RailItem.Watchlist, RailItem.Watchlist), pressed)
        show(current = RailItem.Movies, open = true, focused = RailItem.Avatar)
        hold(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(listOf(RailItem.Watchlist, RailItem.Watchlist, RailItem.Avatar), pressed)
    }

    @Test
    fun `2_C7 the items keep their order, more and the bell at the foot over settings`() {
        show(more = true, open = true)
        assertEquals(
            listOf("Alex Urban", "search", "home", "movies", "shows", "watchlist", "zap", "more", "notifications, 2 unread", "settings"),
            names(),
        )
        shot("tv_rail_with_more")
    }

    @Test
    fun `15_C7 without the server's notices the rail has no bell`() {
        show(bell = null)
        assertEquals(listOf("Alex Urban", "search", "home", "movies", "shows", "watchlist", "zap", "settings"), names())
        shot("tv_rail_no_bell")
    }

    @Test
    fun `15_C7 the bell's count reads 99+ past 99, and the bell says the exact count`() {
        // Past 99 the badge is the same "99+", whatever the count.
        val badges = listOf(100, 120, 1000).map { n ->
            show(bell = RailBell(n), open = true)
            assertEquals(listOf("notifications, $n unread"), names().filter { it.startsWith("notifications") })
            val drawn = picture()
            assertTrue("$n unread: a badge", drawn.inside(badgeCorner(cell("notifications, $n unread"))).any { close(it, ChinoAccent) })
            drawn.inside(cell("notifications, $n unread"))
        }
        assertTrue("100 and 120 unread draw the same badge", badges[0] == badges[1])
        assertTrue("100 and 1000 unread draw the same badge", badges[0] == badges[2])
        show(bell = RailBell(99), open = true)
        assertTrue("99 unread is 99, not 99+", badges[0] != picture().inside(cell("notifications, 99 unread")))
        show(bell = RailBell(1), open = true)
        assertEquals(listOf("notifications, 1 unread"), names().filter { it.startsWith("notifications") })
        show(bell = RailBell(120), open = true)
        shot("tv_rail_count_99plus")
    }

    @Test
    fun `15_C7 the bell with nothing unread is notifications, with no count`() {
        show(bell = RailBell(2), open = true)
        assertTrue("2 unread: a badge", picture().inside(badgeCorner(cell("notifications, 2 unread"))).any { close(it, ChinoAccent) })
        show(bell = RailBell(0), open = true)
        assertEquals(listOf("notifications"), names().filter { it.startsWith("notifications") })
        assertFalse("none unread: no badge", picture().inside(badgeCorner(cell("notifications"))).any { close(it, ChinoAccent, within = 40) })
    }

    @Test
    fun `2_C7 the current item is said to be the current page, and no other, the focused one included`() {
        val items = listOf(RailItem.Search, RailItem.Home, RailItem.Movies, RailItem.Shows, RailItem.Watchlist, RailItem.Zap, RailItem.More, RailItem.Notifications, RailItem.Settings)
        for (item in items) {
            val other = if (item == RailItem.Home) RailItem.Search else RailItem.Home
            show(current = item, open = true, more = true, bell = RailBell(0), focused = other)
            val said = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Role)).fetchSemanticsNodes()
                .filter { it.config.getOrNull(SemanticsProperties.StateDescription) != null }
                .map { it.config[SemanticsProperties.ContentDescription].single() to it.config[SemanticsProperties.StateDescription] }
            assertEquals("current $item, focus on $other", listOf(item.name.lowercase() to "current page"), said)
        }
    }

    @Test
    fun `2_C7 on a screen that is no item's no item is current`() {
        show(current = null)
        assertEquals(listOf<String>(), names().filter { node(it).config.getOrNull(SemanticsProperties.StateDescription) != null })
        assertNull(node("home").config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun `2_C7 the rail opens easing out, growing less with every frame`() {
        show(open = false)
        compose.mainClock.autoAdvance = false
        open = true
        val widths = mutableListOf<Float>()
        repeat(14) {
            compose.mainClock.advanceTimeByFrame()
            widths += panelWidth()
        }
        compose.mainClock.autoAdvance = true
        assertEquals("open within 150 ms and a frame or two: $widths", 496f, widths[11], 1f)
        val steps = widths.zipWithNext { a, b -> b - a }.filter { it > 0.5f }
        assertTrue("it moves: $widths", steps.size >= 5)
        // Easing out: fast at first, then slower; never faster than the frame before.
        steps.zipWithNext().forEach { (a, b) -> assertTrue("each frame grows less than the one before: $widths", b <= a + 0.5f) }
    }

    @Test
    fun `2_C7 the open rail grows for a longer name, to 320 dp at the most`() {
        show(open = true)
        assertEquals("the figure's 248 dp where every name fits", 496f, panelWidth(), 1f)
        // A name of 120 dp - "Benachrichtigungen" in the mono face - needs
        // 48 + 10 + 20 + 14 + 120 + 14 + 16 = 242 dp: 248 still.
        assertEquals(496f, px(openRailWidth(tvDp(120f))), 1f)
        assertEquals("a name of 160 dp: 282 dp", 564f, px(openRailWidth(tvDp(160f))), 1f)
        assertEquals("never past 320 dp", 640f, px(openRailWidth(tvDp(400f))), 1f)
    }

    /** An app dp in px on the 1920 × 1080 screen: 1.5 (UI_SCALE). */
    private fun px(dp: androidx.compose.ui.unit.Dp): Float = dp.value * 1.5f

    private companion object {
        val options = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.02f),
                resultValidator = { it.pixelDifferences <= it.pixelCount * 0.005 },
            ),
        )
    }
}
