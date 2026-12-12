package cloud.nalet.chino.tv.ui.frame

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.theme.ChinoSurface
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.tvDp
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.C7, 15.C7, 2.C9: the TV's rail as figures 2.11 and 2.12 draw it, on a
 * 1920 × 1080 screen (the TV's 960 × 540 dp): closed, a column of icons
 * 104 dp wide with the current item's blue bar; open, 248 dp with each
 * item's name, wider for a longer one, to 320 dp; the items in their order,
 * more and the bell only while they are offered, the bell's count; what a
 * screen reader hears of each. The rail is drawn alone here: no screen has
 * it yet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class RailTest {
    @get:Rule val compose = createComposeRule()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, 0L, 0L)
    private val focus = RailItem.entries.associateWith { FocusRequester() }

    private fun show(
        current: RailItem? = RailItem.Movies,
        open: Boolean = false,
        bell: RailBell? = RailBell(2),
        more: Boolean = false,
        account: Account = alex,
        focused: RailItem? = null,
    ) {
        compose.setContent {
            ChinoTvTheme {
                Page {
                    TvRail(
                        current = current,
                        open = open,
                        account = account,
                        bell = bell,
                        moreShown = more,
                        onItem = {},
                        item = { Modifier.focusRequester(focus.getValue(it)) },
                    )
                }
            }
        }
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
        Box(modifier = Modifier.fillMaxSize().background(ChinoSurface)) { content() }
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)

    /** The rail's items as a screen reader meets them, top to bottom. */
    private fun names(): List<String> = compose.onAllNodes(hasContentDescription("", substring = true))
        .fetchSemanticsNodes()
        .filter { SemanticsProperties.Role in it.config }
        .sortedBy { it.boundsInRoot.top }
        .map { it.config[SemanticsProperties.ContentDescription].single() }

    private fun node(name: String) = compose.onNode(hasContentDescription(name)).fetchSemanticsNode()

    /** The width of the rail's panel, in px on the 1920 × 1080 screen. */
    private fun panelWidth(): Float = compose.onNode(
        androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle),
    ).fetchSemanticsNode().boundsInRoot.width

    @Test
    fun `2_C7 the closed rail is 104 dp of icons with the current item's bar`() {
        show(current = RailItem.Movies)
        assertEquals("208 px", 208f, panelWidth(), 1f)
        val movies = node("movies").boundsInRoot
        assertEquals("the column 48 dp in", 96f, movies.left, 1f)
        assertEquals("an 80-px cell", 80f, movies.width, 1f)
        assertEquals(80f, movies.height, 1f)
        shot("tv_rail_closed")
    }

    @Test
    fun `2_C7 the open rail is 248 dp with the names, the current item focused`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Movies)
        compose.mainClock.advanceTimeBy(400)
        assertEquals("496 px", 496f, panelWidth(), 1f)
        assertEquals("a row of 184 dp", 368f, node("movies").boundsInRoot.width, 8f)
        shot("tv_rail_open_current_focused")
    }

    @Test
    fun `2_C7 the open rail with another item focused keeps the current item's bar`() {
        show(current = RailItem.Movies, open = true, focused = RailItem.Watchlist)
        shot("tv_rail_open_other_focused")
    }

    @Test
    fun `2_C7 2_C9 the open rail with the avatar focused writes the account's name`() {
        show(current = RailItem.Home, open = true, focused = RailItem.Avatar)
        shot("tv_rail_open_avatar_focused")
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
    fun `15_C7 the bell's count reads 99+ past 99, and the bell is notifications without unread`() {
        show(bell = RailBell(120), open = true)
        assertEquals(listOf("notifications, 120 unread"), names().filter { it.startsWith("notifications") })
        shot("tv_rail_count_99plus")
    }

    @Test
    fun `15_C7 the bell with nothing unread is notifications, with no count`() {
        show(bell = RailBell(0), open = true)
        assertEquals(listOf("notifications"), names().filter { it.startsWith("notifications") })
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasText("0")).fetchSemanticsNodes().size)
    }

    @Test
    fun `2_C7 the current item is said to be the current page, and no other`() {
        show(current = RailItem.Watchlist)
        assertEquals("current page", node("watchlist").config.getOrNull(SemanticsProperties.StateDescription))
        assertNull(node("movies").config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun `2_C7 on a screen that is no item's no item is current`() {
        show(current = null)
        assertEquals(listOf<String>(), names().filter { node(it).config.getOrNull(SemanticsProperties.StateDescription) != null })
    }

    @Test
    fun `2_C7 the open rail grows for a longer name, to 320 dp at the most`() {
        show(open = true)
        compose.mainClock.advanceTimeBy(400)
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
