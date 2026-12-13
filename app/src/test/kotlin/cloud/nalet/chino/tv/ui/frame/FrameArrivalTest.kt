package cloud.nalet.chino.tv.ui.frame

import android.os.Looper
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.tv.material3.Text
import cloud.nalet.chino.tv.data.AccountSettings
import cloud.nalet.chino.tv.data.LastKnownInMemory
import cloud.nalet.chino.tv.data.ListsByKind
import cloud.nalet.chino.tv.data.NoticesRepository
import cloud.nalet.chino.tv.data.ServerFeatures
import cloud.nalet.chino.tv.data.SettingsStore
import cloud.nalet.chino.tv.data.UserFlagsRepository
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.ServerConfigResponse
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.auth.ActiveChoice
import cloud.nalet.chino.tv.data.auth.StreamTokenManager
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import cloud.nalet.chino.tv.feedback.BugReporter
import cloud.nalet.chino.tv.feedback.FilePendingReportStore
import cloud.nalet.chino.tv.ui.browse.BrowseScreen
import cloud.nalet.chino.tv.ui.browse.BrowseUiState
import cloud.nalet.chino.tv.ui.browse.BrowseViewModel
import cloud.nalet.chino.tv.ui.library.BrowseFilter
import cloud.nalet.chino.tv.ui.library.LibraryContent
import cloud.nalet.chino.tv.ui.library.LibraryScreen
import cloud.nalet.chino.tv.ui.library.LibraryUiState
import cloud.nalet.chino.tv.ui.library.LibraryViewModel
import cloud.nalet.chino.tv.ui.notices.NoticesBell
import cloud.nalet.chino.tv.ui.notices.NoticesScreen
import cloud.nalet.chino.tv.ui.notices.NoticesViewModel
import cloud.nalet.chino.tv.ui.person.PersonScreen
import cloud.nalet.chino.tv.ui.person.PersonUiState
import cloud.nalet.chino.tv.ui.person.PersonViewModel
import cloud.nalet.chino.tv.ui.profile.ProfileScreen
import cloud.nalet.chino.tv.ui.profile.ProfileUiState
import cloud.nalet.chino.tv.ui.profile.ProfileViewModel
import cloud.nalet.chino.tv.ui.settings.SettingsScreen
import cloud.nalet.chino.tv.ui.settings.SettingsViewModel
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.ShellScreen
import cloud.nalet.chino.tv.ui.watchlist.WatchlistScreen
import cloud.nalet.chino.tv.ui.watchlist.WatchlistUiState
import cloud.nalet.chino.tv.ui.watchlist.WatchlistViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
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
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted

/**
 * 2.11 on the real screens, where the frame's focus rules meet what the
 * person did: a focus moved in the rail while the watchlist, a person's page
 * or the account page loads stays there once drawn, and so where the load
 * failed on home or movies - "try again" takes none itself. A focus moved
 * inside a card's menu is the screen's: home loading again leaves it there.
 * The notices hold the focus on the rail while there are none, and a notice
 * that comes takes it only where the person hasn't moved. The bell never
 * shows notices asked for another account. And on settings, Back from what
 * a settings button opened is on that button.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class FrameArrivalTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, Long.MAX_VALUE, 0L)
    private val server = FrameServer()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun tokens() = StreamTokenManager(server.api) { ActiveChoice("viewer", 0) }
    private fun flags() = UserFlagsRepository(server.api, activeChanges = { 0 }) { ActiveChoice("viewer", 0) }
    private fun telemetry() = Telemetry(ctx) { null }
    private fun accountSettings() = AccountSettings(
        server.api, CoroutineScope(SupervisorJob() + Dispatchers.IO), activeChanges = { 0 }, lastKnown = LastKnownInMemory(),
    ) { ActiveChoice("viewer", 0) }

    private fun library() = LibraryViewModel(
        api = server.api, streamTokens = tokens(), telemetry = telemetry(), baseUrl = "https://media.test/api",
        userFlags = flags(), openedFor = { "viewer" },
    )

    private fun browse(type: String) = BrowseViewModel(
        api = server.api, streamTokens = tokens(), telemetry = telemetry(), userFlags = flags(),
        openedFor = { "viewer" }, baseUrl = "https://media.test/api", type = type,
    )

    private fun show(screen: @Composable () -> Unit) {
        compose.setContent {
            ChinoTvTheme {
                Remote()
                ShellScreen { screen() }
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

    private fun press(code: Int) {
        for (action in listOf(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.ACTION_UP)) {
            compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, 0)) }
            settle()
        }
    }

    /** Runs the main thread's queue - the server's answers - until [ready]. */
    private fun drawn(ready: () -> Boolean) {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ready()
        }
        settle()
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

    /** All that the focused thing says: its descriptions and its texts. */
    private fun words(): String {
        val node = focusedNodes().single()
        return (node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }).joinToString(" ")
    }

    private fun railOpen(): Boolean = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
        .fetchSemanticsNode().boundsInRoot.width > 300f

    private fun shows(text: String): Boolean = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /**
     * The screen loads while the rail holds the focus; the person moves it
     * there - Down, or Up where the rail holds it at its foot - and the
     * screen is drawn, or fails: the focus stays where the person put it.
     */
    private fun movedWhileLoading(fails: Boolean = false, ready: () -> Boolean) {
        val holding = focused()
        assertTrue("while it loads the rail is open", railOpen())
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        if (focused() == holding) press(NativeKeyEvent.KEYCODE_DPAD_UP)
        val moved = focused()
        assertNotEquals("moved in the rail", holding, moved)
        server.release(fails)
        drawn(ready)
        assertEquals("moved, it stays", moved, focused())
        assertTrue("and the rail stays open", railOpen())
    }

    // ── A4: the arrival's last step is a give, never a put ───────────────

    @Test
    fun `2_11 the watchlist loading - a focus moved in the rail stays there once drawn`() {
        server.holding = true
        val vm = WatchlistViewModel(
            api = server.api, streamTokens = tokens(), userFlags = flags(), telemetry = telemetry(),
            baseUrl = "https://media.test/api",
            listsByKind = ListsByKind(ServerFeatures(kept = false, keep = {}) { ServerConfigResponse.Features(watchlistKinds = false) }, accountSettings()),
        )
        show {
            WatchlistScreen(
                viewModel = vm, onItemSelected = {}, onHomeNav = {}, onMoviesNav = {}, onSeriesNav = {}, onSearch = {},
                onSettings = {}, onWatchlist = {}, onAccountClick = {}, onZapNav = {}, activeAccount = alex,
            )
        }
        assertEquals("watchlist", focused())
        movedWhileLoading { vm.state.value is WatchlistUiState.Ready }
    }

    @Test
    fun `2_11 a person's page loading - a focus moved in the rail stays there once drawn`() {
        server.holding = true
        val vm = PersonViewModel(server.api, tokens(), telemetry(), "https://media.test/api", "p1", flags())
        show { PersonScreen(viewModel = vm, onItemSelected = {}, onZapNav = {}, activeAccount = alex) }
        assertEquals("home", focused())
        movedWhileLoading { vm.state.value is PersonUiState.Ready }
    }

    @Test
    fun `2_11 the account page loading - a focus moved in the rail stays there once drawn`() {
        server.holding = true
        val vm = ProfileViewModel(server.api, tokens(), telemetry(), "https://media.test/api")
        show { ProfileScreen(viewModel = vm, onItemSelected = {}, onZapNav = {}, activeAccount = alex) }
        assertEquals("settings", focused())
        movedWhileLoading { vm.state.value is ProfileUiState.Ready }
    }

    // ── A6, A7: "try again" takes no focus itself ────────────────────────

    @Test
    fun `2_11 home failing to load - a focus moved in the rail stays there, try again takes none`() {
        server.holding = true
        val vm = library()
        show { LibraryScreen(viewModel = vm, onZap = {}, activeAccount = alex) }
        assertEquals("home", focused())
        movedWhileLoading(fails = true) { vm.state.value is LibraryUiState.Error }
        assertTrue("the error shows", shows("try again"))
        // Untouched, it is the page's: Right onto it.
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("try again", focused())
    }

    @Test
    fun `2_11 movies failing to load - a focus moved in the rail stays there, try again takes none`() {
        server.holding = true
        val vm = browse("movie")
        show {
            BrowseScreen(
                viewModel = vm, pageTitle = "Movies", type = "movie", onItemSelected = {}, onHomeNav = {}, onMoviesNav = {},
                onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {}, onAccountClick = {},
                activeAccount = alex,
            )
        }
        assertEquals("movies", focused())
        movedWhileLoading(fails = true) { vm.state.value is BrowseUiState.Error }
        assertTrue("the error shows", shows("try again"))
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("try again", focused())
    }

    // ── O2: a focus moved inside a layer is the screen's ─────────────────

    /** OK held, as a remote holds it: its press, repeats, its release. */
    private fun holdOk() {
        val code = NativeKeyEvent.KEYCODE_DPAD_CENTER
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_DOWN, code, 0)) }
        settle()
        for (r in 1..5) {
            compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_DOWN, code, r)) }
            settle()
        }
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, NativeKeyEvent.ACTION_UP, code, 0)) }
        settle()
    }

    /**
     * Home in a route of its own, back from a card's title on that card -
     * no arrow pressed on it since - and the card's menu opened by a held
     * OK: what has the focus in the menu.
     */
    private fun cardMenuBackFromATitle(vm: LibraryViewModel): String {
        show {
            val nav = rememberNavController()
            NavHost(nav, startDestination = "home") {
                composable("home") { LibraryScreen(viewModel = vm, onItemSelected = { nav.navigate("title") }, onZap = {}, activeAccount = alex) }
                composable("title") { StandIn("the title's page") }
            }
        }
        drawn { vm.state.value is LibraryUiState.Ready && focusedNodes().size == 1 }
        assertEquals("play", focused())
        // Down past the hero's buttons onto the first shelf.
        var downs = 0
        while (!words().contains("Harbour Light") && downs++ < 4) press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        val card = words()
        assertTrue("a card: $card", card.contains("Harbour Light"))
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        drawn { focusedNodes().size == 1 && focused() == "the title's page" }
        press(NativeKeyEvent.KEYCODE_BACK)
        drawn { focusedNodes().size == 1 && focused() != "the title's page" }
        assertEquals("back on the card", card, words())
        holdOk()
        val inMenu = words()
        assertNotEquals("the card's menu has the focus", card, inMenu)
        assertTrue("the card's menu is up", shows("mark as watched"))
        return inMenu
    }

    @Test
    fun `2_11 a focus moved inside a card's menu stays there while home loads again`() {
        val vm = library()
        val first = cardMenuBackFromATitle(vm)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        val moved = words()
        assertNotEquals("Down moved in the menu", first, moved)
        // Home loads again: the rail would hold the focus while it loads.
        server.holding = true
        compose.runOnUiThread { vm.refresh() }
        settle()
        assertEquals("the focus stays in the menu while home loads", moved, words())
        assertFalse(railOpen())
        server.release()
        drawn { vm.state.value is LibraryUiState.Ready }
        assertEquals("and once drawn", moved, words())
    }

    @Test
    fun `2_14 a card's menu keeps the focus while home loads again, though no arrow moved it`() {
        val vm = library()
        val first = cardMenuBackFromATitle(vm)
        server.holding = true
        compose.runOnUiThread { vm.refresh() }
        settle()
        assertEquals("the menu keeps the focus while home loads", first, words())
        server.release()
        drawn { vm.state.value is LibraryUiState.Ready }
        assertEquals("drawn again, the menu keeps the focus", first, words())
        assertFalse(railOpen())
    }

    @Test
    fun `2_14 the new-list dialog keeps the focus while the watchlist loads again`() {
        val vm = WatchlistViewModel(
            api = server.api, streamTokens = tokens(), userFlags = flags(), telemetry = telemetry(),
            baseUrl = "https://media.test/api",
            listsByKind = ListsByKind(ServerFeatures(kept = false, keep = {}) { ServerConfigResponse.Features(watchlistKinds = false) }, accountSettings()),
        )
        show {
            WatchlistScreen(
                viewModel = vm, onItemSelected = {}, onHomeNav = {}, onMoviesNav = {}, onSeriesNav = {}, onSearch = {},
                onSettings = {}, onWatchlist = {}, onAccountClick = {}, onZapNav = {}, activeAccount = alex,
            )
        }
        drawn { vm.state.value is WatchlistUiState.Ready && focusedNodes().size == 1 }
        val button = hasText("new list") and hasClickAction()
        compose.onNode(button).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.onNode(button).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val field = SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)
        compose.onNode(field).assertIsFocused()
        server.holding = true
        compose.runOnUiThread { vm.refresh() }
        settle()
        compose.onNode(field).assertIsFocused()
        server.release()
        drawn { vm.state.value is WatchlistUiState.Ready }
        compose.onNode(field).assertIsFocused()
        assertFalse(railOpen())
    }

    // ── the notices: N1, N2; the bell: B3 ────────────────────────────────

    /** The notices' server: while [holding], it answers nothing, and
     *  [release] answers what was asked meanwhile with [answer]. */
    private inner class NoticesServer(var answer: String) {
        @Volatile var holding = false
        private val held = mutableListOf<Continuation<Any?>>()

        val api: ChinoApi = java.lang.reflect.Proxy.newProxyInstance(ChinoApi::class.java.classLoader, arrayOf(ChinoApi::class.java)) { _, method, args ->
            when (method.name) {
                "notices" -> if (holding) {
                    @Suppress("UNCHECKED_CAST")
                    synchronized(held) { held += args.last() as Continuation<Any?> }
                    COROUTINE_SUSPENDED
                } else {
                    Json.parseToJsonElement(answer)
                }
                "hashCode" -> 0
                "equals" -> false
                "toString" -> "the notices"
                else -> throw java.io.IOException("not asked here")
            }
        } as ChinoApi

        fun release() {
            holding = false
            val asked = synchronized(held) { held.toList().also { held.clear() } }
            for (c in asked) c.intercepted().resumeWith(Result.success<JsonElement>(Json.parseToJsonElement(answer)))
        }
    }

    private val one = """{"notices":[{"id":"00000001-0000-4000-8000-000000000001","addon":"sample","addonTitle":"Sample addon",""" +
        """"addonIcon":"puzzle","title":"A new title in the library","body":"","link":"","itemId":"",""" +
        """"createdAt":"2026-12-10T22:56:08Z","readAt":null}],"unread":1,"available":true}"""
    private val none = """{"notices":[],"unread":0,"available":true}"""

    private fun notices(repo: NoticesRepository) {
        val vm = NoticesViewModel(repo, CoroutineScope(SupervisorJob() + Dispatchers.IO), telemetry())
        show { NoticesScreen(viewModel = vm, onItemSelected = {}, noticesBell = NoticesBell(repo) {}, onZapNav = {}, activeAccount = alex) }
    }

    @Test
    fun `15_C7 2_11 the notices with none - the rail holds the focus on the bell, open`() {
        val answers = NoticesServer(none)
        val repo = NoticesRepository(api = { answers.api }, activeAccount = { "a1" })
        runBlocking { repo.refresh("a1") }
        notices(repo)
        drawn { focusedNodes().size == 1 }
        assertEquals("notifications", focused())
        assertTrue(railOpen())
    }

    @Test
    fun `15_C7 2_11 the notices loading - a focus moved in the rail stays there once a notice comes`() {
        val answers = NoticesServer(one).apply { holding = true }
        val repo = NoticesRepository(api = { answers.api }, activeAccount = { "a1" })
        notices(repo)
        drawn { focusedNodes().size == 1 }
        // No answer yet, so no bell: the rail holds the focus on home.
        assertEquals("home", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("movies", focused())
        answers.release()
        drawn { shows("A new title in the library") }
        assertEquals("moved, it stays", "movies", focused())
        assertTrue(railOpen())
    }

    @Test
    fun `15_C7 the bell shows nothing of notices asked for another account`() {
        var active = "b2"
        val answers = NoticesServer(one)
        val repo = NoticesRepository(api = { answers.api }, activeAccount = { active })
        // Asked while another account was active; that account's answer is in.
        runBlocking { repo.refresh("b2") }
        show {
            LibraryContent(
                movies = server.titles, series = emptyList(), continueWatching = emptyList(),
                watchlist = emptySet(), baseUrl = "https://media.test", streamToken = "t",
                genres = emptyList(), filter = BrowseFilter(), heroItem = server.titles.first(), heroCount = 1,
                onItemSelected = {}, onHeroPlay = {}, onSearch = {}, onSettings = {}, onWatchlist = {},
                onAccountClick = {}, onMoviesNav = {}, onSeriesNav = {}, noticesBell = NoticesBell(repo) {},
                activeAccount = alex, onFilterChange = {}, onZap = {},
            )
        }
        drawn { focusedNodes().size == 1 }
        val names = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
            .fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.ContentDescription] }
        assertFalse("no bell for Alex from another account's notices: $names", names.any { it.startsWith("notifications") })
    }

    // ── A2: movies and shows come back to the card ───────────────────────

    /** Movies or shows in a route of their own: OK on a card that is not
     *  the first opens its title's page; Back from it is on that card. */
    private fun backFromATitle(type: String, name: String) {
        val vm = browse(type)
        show {
            val nav = rememberNavController()
            NavHost(nav, startDestination = "browse") {
                composable("browse") {
                    BrowseScreen(
                        viewModel = vm, pageTitle = name, type = type, onItemSelected = { nav.navigate("title") }, onHomeNav = {},
                        onMoviesNav = {}, onSeriesNav = {}, onSearch = {}, onSettings = {}, onWatchlist = {}, onZapNav = {},
                        onAccountClick = {}, activeAccount = alex,
                    )
                }
                composable("title") { StandIn("the title's page") }
            }
        }
        drawn { vm.state.value is BrowseUiState.Ready && focusedNodes().size == 1 }
        assertEquals("all genres", focused())
        // Down onto the cards, then their second row, its second card.
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        press(NativeKeyEvent.KEYCODE_DPAD_RIGHT)
        val card = focused()
        assertTrue("a card on the second row: $card", card.contains("Harbour Light 8"))
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        drawn { focusedNodes().size == 1 && focused() == "the title's page" }
        press(NativeKeyEvent.KEYCODE_BACK)
        drawn { focusedNodes().size == 1 && focused() != "the title's page" }
        assertEquals("Back: on the card", card, focused())
        assertFalse(railOpen())
    }

    @Test
    fun `2_11 movies - Back from a title's page is on its card`() = backFromATitle("movie", "Movies")

    @Test
    fun `2_11 shows - Back from a title's page is on its card`() = backFromATitle("series", "Shows")

    // ── A3: settings comes back to its button ────────────────────────────

    @Test
    fun `2_11 settings - Back from your account is on see your account`() {
        val vm = SettingsViewModel(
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
        show {
            val nav = rememberNavController()
            NavHost(nav, startDestination = "settings") {
                composable("settings") {
                    SettingsScreen(
                        viewModel = vm, serverHost = "media.test", onZapNav = {}, activeAccount = alex,
                        onProfile = { nav.navigate("account") }, onSwitchAccount = {}, onDeleteAccount = {}, onChangeServer = {},
                    )
                }
                composable("account") { StandIn("your account") }
            }
        }
        val button = hasText("see your account") and hasClickAction()
        compose.onNode(button).performSemanticsAction(SemanticsActions.RequestFocus)
        settle()
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        drawn { focusedNodes().size == 1 && focused() == "your account" }
        press(NativeKeyEvent.KEYCODE_BACK)
        drawn { focusedNodes().size == 1 && shows("settings") }
        assertEquals("see your account", focused())
        assertFalse(railOpen())
    }

    /** What a screen opened: one thing with the focus. */
    @Composable
    private fun StandIn(name: String) {
        val focus = remember { FocusRequester() }
        Text(name, modifier = Modifier.semantics { contentDescription = name }.focusRequester(focus).focusable())
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}
