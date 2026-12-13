package cloud.nalet.chino.tv.ui.frame

import android.os.Looper
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.NoticesRepository
import cloud.nalet.chino.tv.data.ServerFeatures
import cloud.nalet.chino.tv.data.ListsByKind
import cloud.nalet.chino.tv.data.AccountSettings
import cloud.nalet.chino.tv.data.LastKnownInMemory
import cloud.nalet.chino.tv.data.SettingsStore
import cloud.nalet.chino.tv.data.UserFlagsRepository
import cloud.nalet.chino.tv.data.addons.AddonRoute
import cloud.nalet.chino.tv.data.addons.Contribution
import cloud.nalet.chino.tv.data.addons.ContentRead
import cloud.nalet.chino.tv.data.addons.ContributionContent
import cloud.nalet.chino.tv.data.addons.HandClock
import cloud.nalet.chino.tv.data.addons.Slot
import cloud.nalet.chino.tv.data.addons.Template
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.ServerConfigResponse
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.auth.ActiveChoice
import cloud.nalet.chino.tv.data.auth.StreamTokenManager
import cloud.nalet.chino.tv.feedback.BugReporter
import cloud.nalet.chino.tv.feedback.FilePendingReportStore
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import cloud.nalet.chino.tv.ui.addons.AddonPageScreen
import cloud.nalet.chino.tv.ui.addons.ListedReads
import cloud.nalet.chino.tv.ui.addons.LocalAddonGo
import cloud.nalet.chino.tv.ui.addons.LocalAddonMore
import cloud.nalet.chino.tv.ui.addons.LocalAddonPictures
import cloud.nalet.chino.tv.ui.addons.LocalAddonReads
import cloud.nalet.chino.tv.ui.addons.LocalPageTimers
import cloud.nalet.chino.tv.ui.addons.MoreScreen
import cloud.nalet.chino.tv.ui.addons.ROWS
import cloud.nalet.chino.tv.ui.addons.RecordedGo
import cloud.nalet.chino.tv.ui.addons.paintedPictures
import cloud.nalet.chino.tv.ui.browse.BrowseScreen
import cloud.nalet.chino.tv.ui.browse.BrowseUiState
import cloud.nalet.chino.tv.ui.browse.BrowseViewModel
import cloud.nalet.chino.tv.ui.library.BrowseFilter
import cloud.nalet.chino.tv.ui.library.LibraryContent
import cloud.nalet.chino.tv.ui.library.LibraryScreen
import cloud.nalet.chino.tv.ui.library.LibraryUiState
import cloud.nalet.chino.tv.ui.library.LibraryViewModel
import cloud.nalet.chino.tv.ui.navigation.Routes
import cloud.nalet.chino.tv.ui.notices.NoticesBell
import cloud.nalet.chino.tv.ui.notices.NoticesScreen
import cloud.nalet.chino.tv.ui.notices.NoticesViewModel
import cloud.nalet.chino.tv.ui.person.PersonScreen
import cloud.nalet.chino.tv.ui.person.PersonViewModel
import cloud.nalet.chino.tv.ui.profile.ProfileScreen
import cloud.nalet.chino.tv.ui.profile.ProfileViewModel
import cloud.nalet.chino.tv.ui.search.SearchContent
import cloud.nalet.chino.tv.ui.search.SearchUiState
import cloud.nalet.chino.tv.ui.settings.SettingsScreen
import cloud.nalet.chino.tv.ui.settings.SettingsViewModel
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.ShellScreen
import cloud.nalet.chino.tv.ui.watchlist.WatchlistScreen
import cloud.nalet.chino.tv.ui.watchlist.WatchlistViewModel
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.C7, 15.C7, 2.C9 on the real screens: every framed screen has the one
 * rail, no top bar. Arriving, the page has the focus and the rail is closed;
 * the rail marks the screen's own item and only that - none on a person's
 * page - and Left opens it onto that item (home where none is). The avatar
 * says the account's name; the bell says the unread count and opens the
 * notices. While a screen loads the rail holds the focus, and the page takes
 * it once drawn - unless the person moved it in the rail meanwhile. Back in
 * a loading home leaves neither the rail nor the app. A held OK on the
 * current item starts the view over once, and its repeats and release press
 * nothing on the page.
 *
 * Each screen is drawn closed and open, 1920 × 1080 px, in
 * src/test/screenshots/frame_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class FramedScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, Long.MAX_VALUE, 0L)
    private val server = FrameServer()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val unreadName = "notifications, 1 unread"
    private val railNames = setOf(
        "Alex Urban", "Account", "search", "home", "movies", "shows", "watchlist", "zap", "more", "notifications", unreadName, "settings",
    )

    // ── the server's parts ───────────────────────────────────────────────

    /** The person's notices: one, unread. */
    private val notices = NoticesRepository(
        api = {
            java.lang.reflect.Proxy.newProxyInstance(ChinoApi::class.java.classLoader, arrayOf(ChinoApi::class.java)) { _, method, _ ->
                when (method.name) {
                    "notices" -> Json.parseToJsonElement(
                        """{"notices":[{"id":"00000001-0000-4000-8000-000000000001","addon":"sample","addonTitle":"Sample addon",""" +
                            """"addonIcon":"puzzle","title":"A new title in the library","body":"","link":"","itemId":"",""" +
                            """"createdAt":"2026-12-10T22:56:08Z","readAt":null}],"unread":1,"available":true}""",
                    )
                    "hashCode" -> 0
                    "equals" -> false
                    "toString" -> "the notices"
                    else -> throw java.io.IOException("not asked here")
                }
            } as ChinoApi
        },
        activeAccount = { "a1" },
    )
    private var noticesOpened = 0
    private val bell = NoticesBell(notices) { noticesOpened++ }

    private val discover = Contribution("requests", "requests", "discover", Slot.Page, Template.Rows, "discover", "globe")
    private val reads = ListedReads(listOf(discover)) { _, _ -> ContentRead.Answered(ContributionContent.Rows(ROWS, "")) }

    private fun tokens(api: ChinoApi = server.api) = StreamTokenManager(api) { ActiveChoice("viewer", 0) }
    private fun flags(api: ChinoApi = server.api) = UserFlagsRepository(api, activeChanges = { 0 }) { ActiveChoice("viewer", 0) }
    private fun telemetry() = Telemetry(ctx) { null }

    private fun browse(type: String) = BrowseViewModel(
        api = server.api, streamTokens = tokens(), telemetry = telemetry(), userFlags = flags(),
        openedFor = { "viewer" }, baseUrl = "https://media.test/api", type = type,
    )

    private fun library() = LibraryViewModel(
        api = server.api, streamTokens = tokens(), telemetry = telemetry(), baseUrl = "https://media.test/api",
        userFlags = flags(), openedFor = { "viewer" },
    )

    private fun accountSettings() = AccountSettings(
        server.api, CoroutineScope(SupervisorJob() + Dispatchers.IO), activeChanges = { 0 }, lastKnown = LastKnownInMemory(),
    ) { ActiveChoice("viewer", 0) }

    private fun settings() = SettingsViewModel(
        store = SettingsStore(ctx),
        telemetry = telemetry(),
        bugReporter = BugReporter(server.api, emptyMap(), FilePendingReportStore(ctx.cacheDir)),
        serverHost = "media.test",
        takesReports = { true },
        subtitleLanguages = { listOf("en", "de") },
        kindsOffered = { false },
        kindsOfferedNow = { false },
        accountSettings = accountSettings(),
    )

    private fun watchlist() = WatchlistViewModel(
        api = server.api, streamTokens = tokens(), userFlags = flags(), telemetry = telemetry(),
        baseUrl = "https://media.test/api",
        listsByKind = ListsByKind(ServerFeatures(kept = false, keep = {}) { ServerConfigResponse.Features(watchlistKinds = false) }, accountSettings()),
    )

    // ── drawing ──────────────────────────────────────────────────────────

    private var heroPlays = 0

    /** Home's page, its titles drawn. */
    @Composable
    private fun Home(account: Account? = alex) = LibraryContent(
        movies = server.titles, series = emptyList(), continueWatching = emptyList(),
        watchlist = emptySet(), baseUrl = "https://media.test", streamToken = "t",
        genres = emptyList(), filter = BrowseFilter(), heroItem = server.titles.first(), heroCount = 1,
        onItemSelected = {}, onHeroPlay = { heroPlays++ }, onSearch = {}, onSettings = {}, onWatchlist = {},
        onAccountClick = {}, onMoviesNav = {}, onSeriesNav = {}, noticesBell = bell,
        activeAccount = account, onFilterChange = {}, onZap = {},
    )

    private fun show(screen: @Composable () -> Unit) {
        compose.setContent {
            val context = LocalContext.current
            val pictures = remember(context) { paintedPictures(context) }
            @Suppress("DEPRECATION")
            CompositionLocalProvider(
                LocalAddonPictures provides pictures,
                coil.compose.LocalImageLoader provides pictures,
                LocalAddonReads provides reads,
                LocalAddonGo provides RecordedGo(pages = true),
                LocalAddonMore provides {},
                LocalPageTimers provides HandClock(),
            ) {
                ChinoTvTheme {
                    Remote()
                    ShellScreen { screen() }
                }
            }
        }
        settle()
    }

    /** A TV's remote: the keyboard's input mode, as on a TV. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun send(action: Int, code: Int, repeat: Int = 0) {
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, repeat)) }
        settle()
    }

    private fun press(code: Int) {
        send(NativeKeyEvent.ACTION_DOWN, code)
        send(NativeKeyEvent.ACTION_UP, code)
    }

    /** OK held: its press, five repeats, its release. */
    private fun holdOk() {
        send(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_CENTER)
        for (r in 1..5) send(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_CENTER, r)
        send(NativeKeyEvent.ACTION_UP, NativeKeyEvent.KEYCODE_DPAD_CENTER)
    }

    private fun focusedNodes(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes()

    /** What has the focus: its description, else its text; exactly one thing. */
    private fun focused(): String {
        val nodes = focusedNodes()
        assertEquals("exactly one thing has the focus", 1, nodes.size)
        val node = nodes.single()
        return node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
            ?: "?"
    }

    private fun inRail(): Boolean = focused() in railNames

    private fun panelWidth(): Float = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        .fetchSemanticsNode().boundsInRoot.width

    private fun railOpen(): Boolean = panelWidth() > 300f

    /** The rail's items marked current. */
    private fun current(): List<String> = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "current page"))
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].single() }

    /** Waits until the page has the focus. */
    private fun arrived() {
        compose.waitUntil(5_000) { focusedNodes().size == 1 && !inRail() }
        settle()
    }

    private fun shot(name: String) = compose.onRoot().captureRoboImage("src/test/screenshots/$name.png", roborazziOptions = options)

    /**
     * The screen [name] arrived: the page has the focus, the rail is closed
     * and marks [current] alone; the avatar says the account's name and the
     * bell its count. Left opens the rail onto [lands]; Right closes it, the
     * focus back where it was.
     */
    private fun framed(name: String, current: String?, lands: String = current ?: "home", left: Int = 1) {
        arrived()
        val first = focused()
        assertFalse("arriving, nothing in the rail has the focus ($first)", inRail())
        assertEquals("arriving, the rail is closed: 104 dp", 208f, panelWidth(), 1f)
        assertEquals("the current item", listOfNotNull(current), current())
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Alex Urban"))).assertExists()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(unreadName))).assertExists()
        shot("frame_${name}_closed")
        repeat(left) { press(NativeKeyEvent.KEYCODE_DPAD_LEFT) }
        assertEquals("Left from $first opens the rail onto", lands, focused())
        assertTrue("the rail is open", railOpen())
        shot("frame_${name}_open")
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Right closes it, back on the page", first, focused())
        assertFalse(railOpen())
    }

    // ── every framed screen ──────────────────────────────────────────────

    @Test
    fun `2_C7 home - the page has the focus, home is current`() {
        show { Home() }
        framed("home", "home")
    }

    @Test
    fun `2_C7 movies - the page has the focus, movies is current`() {
        val vm = browse("movie")
        show {
            BrowseScreen(
                viewModel = vm, pageTitle = "Movies", type = "movie", onItemSelected = {}, onHomeNav = {}, onMoviesNav = {},
                onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {}, onAccountClick = {},
                noticesBell = bell, activeAccount = alex,
            )
        }
        framed("movies", "movies")
    }

    @Test
    fun `2_C7 shows - the page has the focus, shows is current`() {
        val vm = browse("series")
        show {
            BrowseScreen(
                viewModel = vm, pageTitle = "Shows", type = "series", onItemSelected = {}, onHomeNav = {}, onMoviesNav = {},
                onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {}, onAccountClick = {},
                noticesBell = bell, activeAccount = alex,
            )
        }
        framed("shows", "shows")
    }

    @Test
    fun `2_C7 watchlist - the page has the focus, watchlist is current`() {
        val vm = watchlist()
        show {
            WatchlistScreen(
                viewModel = vm, onItemSelected = {}, onHomeNav = {}, onMoviesNav = {}, onSeriesNav = {}, onSearch = {},
                onSettings = {}, onWatchlist = {}, onAccountClick = {}, onZapNav = {}, noticesBell = bell, activeAccount = alex,
            )
        }
        framed("watchlist", "watchlist")
    }

    @Test
    fun `2_C7 9_5 search - the field is on the page and has the focus, search is current`() {
        show {
            SearchContent(
                query = "", state = SearchUiState.Empty, emptySlot = emptyList(), slotActionStates = emptyMap(),
                onQueryChange = {}, onSlotAction = {}, onItemSelected = {}, onZapNav = {}, noticesBell = bell, activeAccount = alex,
            )
        }
        val field = compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.SetText))
            .fetchSemanticsNode().boundsInRoot
        assertTrue("the field on the page, past 132 dp: $field", field.left >= 264f)
        assertTrue("the field at the page's top: $field", field.top < 120f)
        framed("search", "search")
    }

    @Test
    fun `2_C7 15_C7 notifications - a notice has the focus, the bell is current`() {
        runBlocking { notices.refresh("a1") }
        val vm = NoticesViewModel(notices, CoroutineScope(SupervisorJob() + Dispatchers.IO), telemetry())
        show {
            NoticesScreen(viewModel = vm, onItemSelected = {}, noticesBell = bell, onZapNav = {}, activeAccount = alex)
        }
        framed("notifications", unreadName)
    }

    @Test
    fun `2_C7 settings - the first control has the focus, settings is current`() {
        val vm = settings()
        show {
            SettingsScreen(viewModel = vm, serverHost = "media.test", onZapNav = {}, noticesBell = bell, activeAccount = alex)
        }
        framed("settings", "settings")
    }

    @Test
    fun `2_C7 the account page - the page has the focus, settings is current`() {
        val vm = ProfileViewModel(server.api, tokens(), telemetry(), "https://media.test/api")
        show {
            ProfileScreen(viewModel = vm, onItemSelected = {}, onZapNav = {}, noticesBell = bell, activeAccount = alex)
        }
        framed("account", "settings")
    }

    @Test
    fun `2_C7 a person's page - the page has the focus, nothing is current, and the rail opens onto home`() {
        val vm = PersonViewModel(server.api, tokens(), telemetry(), "https://media.test/api", "p1", flags())
        show {
            PersonScreen(viewModel = vm, onItemSelected = {}, onZapNav = {}, noticesBell = bell, activeAccount = alex)
        }
        framed("person", null)
    }

    @Test
    fun `2_C7 19_5_5 more - its first page has the focus, more is current`() {
        show { MoreScreen(quietNav(noticesBell = bell), activeAccount = alex, onOpen = {}, onGone = {}) }
        framed("more", "more")
    }

    @Test
    fun `2_C7 19_5_5 an addon's page - its first card has the focus, more is current`() {
        show { AddonPageScreen(AddonRoute("requests", "discover"), quietNav(noticesBell = bell), activeAccount = alex, onBack = {}) }
        framed("addon_page", "more")
    }

    // ── 2.C9: the avatar with no account ─────────────────────────────────

    @Test
    fun `2_C9 with no account the rail's avatar is a person's icon named Account, never a button without a name`() {
        show { Home(account = null) }
        arrived()
        val buttons = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
            .fetchSemanticsNodes()
        assertTrue("every button has a name", buttons.all { !it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull().isNullOrBlank() || it.config.getOrNull(SemanticsProperties.Text) != null })
        val rail = buttons.filter { it.boundsInRoot.right <= 208f }.sortedBy { it.boundsInRoot.top }
        assertEquals("the avatar's row first, named Account", "Account", rail.first().config[SemanticsProperties.ContentDescription].single())
        // Up from search: the avatar's row has the focus.
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        assertEquals("Account", focused())
    }

    // ── 15.C7: the bell is the notices' ──────────────────────────────────

    @Test
    fun `15_C7 the bell says the unread count, opens the notices, and is not there while they don't answer`() {
        show { Home() }
        arrived()
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        // home, movies, shows, watchlist, zap, more, then the bell.
        repeat(6) { press(NativeKeyEvent.KEYCODE_DPAD_DOWN) }
        assertEquals(unreadName, focused())
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(1, noticesOpened)
    }

    @Test
    fun `15_C7 with notices that don't answer there is no bell on the rail`() {
        val silent = NoticesRepository(
            api = {
                java.lang.reflect.Proxy.newProxyInstance(ChinoApi::class.java.classLoader, arrayOf(ChinoApi::class.java)) { _, method, _ ->
                    when (method.name) {
                        "notices" -> Json.parseToJsonElement("""{"notices":[],"unread":0,"available":false}""")
                        "hashCode" -> 0
                        "equals" -> false
                        "toString" -> "the notices"
                        else -> throw java.io.IOException("not asked here")
                    }
                } as ChinoApi
            },
            activeAccount = { "a1" },
        )
        show {
            LibraryContent(
                movies = server.titles, series = emptyList(), continueWatching = emptyList(),
                watchlist = emptySet(), baseUrl = "https://media.test", streamToken = "t",
                genres = emptyList(), filter = BrowseFilter(), heroItem = server.titles.first(), heroCount = 1,
                onItemSelected = {}, onHeroPlay = {}, onSearch = {}, onSettings = {}, onWatchlist = {},
                onAccountClick = {}, onMoviesNav = {}, onSeriesNav = {}, noticesBell = NoticesBell(silent) {},
                activeAccount = alex, onFilterChange = {}, onZap = {},
            )
        }
        arrived()
        compose.waitForIdle()
        val names = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
            .fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.ContentDescription] }
        assertFalse("no bell: $names", names.any { it.startsWith("notifications") })
        assertTrue("settings at the foot", "settings" in names)
    }

    // ── 2.11: a loading screen ───────────────────────────────────────────

    /** Runs the main thread's queue - what the server's answers bring back
     *  from the background - until the page is [ready], then lets it draw. */
    private fun drawn(ready: () -> Boolean) {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ready()
        }
        settle()
    }

    /** Home as the app has it: its own route, with nothing behind it. */
    private fun realHome(vm: LibraryViewModel) = show {
        val nav = rememberNavController()
        NavHost(nav, startDestination = Routes.LIBRARY) {
            composable(Routes.LIBRARY) {
                LibraryScreen(viewModel = vm, onHeroPlay = { heroPlays++ }, onZap = {}, noticesBell = bell, activeAccount = alex)
            }
        }
    }

    @Test
    fun `2_11 home loading - the rail holds the focus, open on home, and once drawn the hero's play takes it`() {
        server.holding = true
        val vm = library()
        realHome(vm)
        assertEquals("while home loads", "home", focused())
        assertTrue(railOpen())
        server.release()
        drawn { vm.state.value is LibraryUiState.Ready }
        assertEquals("drawn, the page takes it", "play", focused())
        assertFalse(railOpen())
    }

    @Test
    fun `2_11 home loading - a focus the person moved in the rail stays there once home is drawn`() {
        server.holding = true
        val vm = library()
        realHome(vm)
        assertEquals("home", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("movies", focused())
        server.release()
        drawn { vm.state.value is LibraryUiState.Ready }
        assertEquals("moved, it stays", "movies", focused())
        assertTrue("and the rail stays open", railOpen())
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Right: the page's first focus", "play", focused())
    }

    @Test
    fun `2_C7 home loading - Back in the rail leaves neither the rail nor the app`() {
        server.holding = true
        val vm = library()
        realHome(vm)
        assertEquals("home", focused())
        var took = false
        compose.runOnUiThread {
            took = compose.activity.window.superDispatchKeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_BACK))
        }
        settle()
        assertTrue("Back's press taken in the app", took)
        press(NativeKeyEvent.KEYCODE_BACK)
        assertFalse("the app is not left", compose.activity.isFinishing)
        assertEquals("home", focused())
        assertTrue("the rail stays open", railOpen())
        // Back moved nothing: drawn, the page takes the focus.
        server.release()
        drawn { vm.state.value is LibraryUiState.Ready }
        assertEquals("play", focused())
    }

    @Test
    fun `2_11 movies loading - the rail holds the focus on movies, the first chip takes it once drawn`() {
        server.holding = true
        val vm = browse("movie")
        show {
            BrowseScreen(
                viewModel = vm, pageTitle = "Movies", type = "movie", onItemSelected = {}, onHomeNav = {}, onMoviesNav = {},
                onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {}, onAccountClick = {},
                noticesBell = bell, activeAccount = alex,
            )
        }
        assertEquals("while movies load", "movies", focused())
        assertTrue(railOpen())
        server.release()
        drawn { vm.state.value is BrowseUiState.Ready }
        assertEquals("all genres", focused())
        assertFalse(railOpen())
    }

    @Test
    fun `2_11 movies loading - a focus the person moved in the rail stays there once the page is drawn`() {
        server.holding = true
        val vm = browse("movie")
        show {
            BrowseScreen(
                viewModel = vm, pageTitle = "Movies", type = "movie", onItemSelected = {}, onHomeNav = {}, onMoviesNav = {},
                onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {}, onAccountClick = {},
                noticesBell = bell, activeAccount = alex,
            )
        }
        assertEquals("movies", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        assertEquals("home", focused())
        server.release()
        drawn { vm.state.value is BrowseUiState.Ready }
        assertEquals("moved, it stays", "home", focused())
        assertTrue(railOpen())
    }

    // ── 2.6: OK held on the current item ─────────────────────────────────

    @Test
    fun `2_C7 a held OK on home while on home starts it over once, and its repeats and release don't play the hero`() {
        show { Home() }
        arrived()
        assertEquals("play", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("home", focused())
        holdOk()
        assertEquals("the view over at its first focus", "play", focused())
        assertFalse(railOpen())
        assertEquals("the hero's play not pressed", 0, heroPlays)
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("a fresh OK is the hero's", 1, heroPlays)
    }

    @Test
    fun `2_C7 a held OK on settings while on settings starts it over once, and its repeats and release don't press the first control`() {
        val vm = settings()
        show {
            SettingsScreen(viewModel = vm, serverHost = "media.test", onZapNav = {}, noticesBell = bell, activeAccount = alex)
        }
        arrived()
        val first = focused()
        val before = vm.state.value
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("settings", focused())
        holdOk()
        assertEquals("the view over at its first control", first, focused())
        assertFalse(railOpen())
        assertEquals("the first control not pressed", before, vm.state.value)
    }

    private companion object {
        val options = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.02f),
                resultValidator = { it.pixelDifferences <= it.pixelCount * 0.005 },
            ),
        )
    }
}
