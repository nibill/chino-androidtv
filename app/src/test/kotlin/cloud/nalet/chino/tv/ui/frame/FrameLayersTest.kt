package cloud.nalet.chino.tv.ui.frame

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.AccountSettings
import cloud.nalet.chino.tv.data.LastKnownInMemory
import cloud.nalet.chino.tv.data.ListsByKind
import cloud.nalet.chino.tv.data.ServerFeatures
import cloud.nalet.chino.tv.data.SettingsStore
import cloud.nalet.chino.tv.data.UserFlagsRepository
import cloud.nalet.chino.tv.data.api.ServerConfigResponse
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.auth.ActiveChoice
import cloud.nalet.chino.tv.data.auth.StreamTokenManager
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import cloud.nalet.chino.tv.feedback.BugReporter
import cloud.nalet.chino.tv.feedback.FilePendingReportStore
import cloud.nalet.chino.tv.ui.library.BrowseFilter
import cloud.nalet.chino.tv.ui.library.LibraryContent
import cloud.nalet.chino.tv.ui.person.PersonScreen
import cloud.nalet.chino.tv.ui.person.PersonUiState
import cloud.nalet.chino.tv.ui.person.PersonViewModel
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 2.14 on the real screens: each layer the frame's overlay holds - the
 * report dialog and the language menu on settings, the new-list and the
 * delete-list dialogs on the watchlist, a person's biography, a card's menu
 * on home - keeps the focus while it is up: no arrow leaves it, the rail
 * stays closed, and Back closes it with the focus back on what opened it.
 * An addon's actions and its question: `AddonActionsScreenTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class FrameLayersTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val alex = Account("a1", "Alex Urban", "alex@example.org", "t", null, Long.MAX_VALUE, 0L)
    private val server = FrameServer()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val layer = LayerCheck(compose)

    private fun tokens() = StreamTokenManager(server.api) { ActiveChoice("viewer", 0) }
    private fun flags() = UserFlagsRepository(server.api, activeChanges = { 0 }) { ActiveChoice("viewer", 0) }
    private fun telemetry() = Telemetry(ctx) { null }
    private fun accountSettings() = AccountSettings(
        server.api, CoroutineScope(SupervisorJob() + Dispatchers.IO), activeChanges = { 0 }, lastKnown = LastKnownInMemory(),
    ) { ActiveChoice("viewer", 0) }

    private fun show(screen: @Composable () -> Unit) {
        compose.setContent {
            ChinoTvTheme {
                Remote()
                ShellScreen { screen() }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    /** A TV's remote: the keyboard's input mode, as on a TV. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }

    /** Runs the main thread's queue - the server's answers - until [ready]. */
    private fun drawn(ready: () -> Boolean) {
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ready()
        }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    /** The focus on [what], as a person would have put it there. */
    private fun focus(what: SemanticsMatcher) {
        compose.onNode(what).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun click(what: SemanticsMatcher) {
        compose.onNode(what).performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    // ── settings ─────────────────────────────────────────────────────────

    private fun settings() {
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
        show { SettingsScreen(viewModel = vm, serverHost = "media.test", onZapNav = {}, activeAccount = alex) }
    }

    @Test
    fun `2_14 the report dialog keeps the focus, and Back closes it onto report a problem`() {
        settings()
        val button = hasText("report a problem") and hasClickAction()
        focus(button)
        layer.holds("the report dialog") { click(button) }
    }

    @Test
    fun `2_14 the language menu keeps the focus, and Back closes it onto its row`() {
        settings()
        val row = hasText("Language", substring = true) and SemanticsMatcher.keyIsDefined(SemanticsActions.RequestFocus)
        compose.onAllNodes(row)[0].performSemanticsAction(SemanticsActions.RequestFocus)
        layer.holds("the audio language's menu") { compose.onAllNodes(row)[0].performSemanticsAction(SemanticsActions.OnClick) }
    }

    // ── the watchlist ────────────────────────────────────────────────────

    private fun watchlist(): WatchlistViewModel {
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
        drawn { vm.state.value is WatchlistUiState.Ready }
        return vm
    }

    @Test
    fun `2_14 the new-list dialog keeps the focus, and Back closes it onto new list`() {
        watchlist()
        val button = hasText("new list") and hasClickAction()
        focus(button)
        layer.holds("the new-list dialog") { click(button) }
    }

    @Test
    fun `2_14 the delete-list dialog keeps the focus, and Back closes it onto delete list`() {
        val vm = watchlist()
        compose.runOnUiThread { vm.openList("l2") }
        val button = hasText("delete list") and hasClickAction()
        drawn { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        focus(button)
        layer.holds("the delete-list dialog") { click(button) }
    }

    // ── a person's page ──────────────────────────────────────────────────

    @Test
    fun `2_14 a person's biography keeps the focus, and Back closes it onto read more`() {
        server.longBiography()
        val vm = PersonViewModel(server.api, tokens(), telemetry(), "https://media.test/api", "p1", flags())
        show { PersonScreen(viewModel = vm, onItemSelected = {}, onZapNav = {}, activeAccount = alex) }
        drawn { vm.state.value is PersonUiState.Ready }
        val button = hasText("read more") and hasClickAction()
        drawn { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        focus(button)
        layer.holds("the biography") { click(button) }
    }

    // ── home ─────────────────────────────────────────────────────────────

    @Test
    fun `2_14 a card's menu keeps the focus, and Back closes it onto its card`() {
        show {
            LibraryContent(
                movies = server.titles, series = emptyList(), continueWatching = emptyList(),
                watchlist = emptySet(), baseUrl = "https://media.test", streamToken = "t",
                genres = emptyList(), filter = BrowseFilter(), heroItem = server.titles.first(), heroCount = 1,
                onItemSelected = {}, onHeroPlay = {}, onSearch = {}, onSettings = {}, onWatchlist = {},
                onAccountClick = {}, onMoviesNav = {}, onSeriesNav = {}, noticesBell = null,
                activeAccount = alex, onFilterChange = {}, onZap = {}, onToggleWatched = { _, _ -> },
            )
        }
        val card = hasText("Harbour Light 2") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.onAllNodes(card)[0].performSemanticsAction(SemanticsActions.RequestFocus)
        layer.holds("the card's menu") {
            compose.onAllNodes(card)[0].performSemanticsAction(SemanticsActions.OnLongClick)
        }
    }
}
