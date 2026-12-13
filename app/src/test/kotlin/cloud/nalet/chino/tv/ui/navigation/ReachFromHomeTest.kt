package cloud.nalet.chino.tv.ui.navigation

import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.AppContainer
import cloud.nalet.chino.tv.data.LocalServer
import cloud.nalet.chino.tv.data.ServerConfig
import cloud.nalet.chino.tv.data.ServerConfigStore
import cloud.nalet.chino.tv.data.addons.CONTRIBUTIONS_PATH
import cloud.nalet.chino.tv.data.addons.DISCOVER
import cloud.nalet.chino.tv.data.addons.LIST
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.auth.AccountStore
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 2.C7: with the top bar gone, everything it held is still reached - from
 * home, by keys alone, in the app's own navigation on a server of the
 * test's: search, the notifications, settings, who's watching, more and an
 * addon's page. Who's watching opens over the screen it was opened from,
 * and Back returns there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "w960dp-h540dp-xhdpi")
class ReachFromHomeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private val titles = (1..8).joinToString(",") { """{"id":"m$it","title":"Harbour Light $it","type":"movie","year":${2000 + it}}""" }

    private val server = LocalServer { method, path ->
        when {
            path == "/api/config" -> 200 to """{"features":{"feedback":false,"extensions":true}}"""
            path.startsWith("$CONTRIBUTIONS_PATH?") -> 200 to LIST
            path.startsWith("$CONTRIBUTIONS_PATH/sample/discover") -> 200 to DISCOVER
            path.startsWith("/api/v1/notices") && method == "GET" -> 200 to
                """{"notices":[{"id":"00000001-0000-4000-8000-000000000001","addon":"sample","addonTitle":"Sample addon",""" +
                """"addonIcon":"puzzle","title":"A new title in the library","body":"","link":"","itemId":"",""" +
                """"createdAt":"2026-12-10T22:56:08Z","readAt":null}],"unread":1,"available":true}"""
            path.startsWith("/api/v1/items?") -> 200 to """{"items":[$titles]}"""
            path.startsWith("/api/v1/items/m") && "/" !in path.removePrefix("/api/v1/items/") -> 200 to
                """{"id":"m1","title":"Harbour Light 1","type":"movie","year":2001}"""
            path.startsWith("/api/v1/genres") -> 200 to """{"genres":[]}"""
            path.startsWith("/api/v1/me/continue-watching") -> 200 to """{"items":[]}"""
            path.startsWith("/api/v1/me/stream-token") -> 200 to """{"stream_token":"st"}"""
            path.startsWith("/api/v1/me/watchlists") -> 200 to """{"lists":[]}"""
            else -> null
        }
    }

    private val accounts = AccountStore(
        ctx.getSharedPreferences("reach-from-home-accounts", Context.MODE_PRIVATE).also { it.edit().clear().commit() },
    )

    init {
        runBlocking {
            ServerConfigStore(ctx).save(
                ServerConfig(baseUrl = "${server.origin}/api/", issuer = "${server.origin}/realms/test", clientId = "chino-tv"),
            )
            ServerConfigStore(ctx).saveContributions(null)
            accounts.addOrUpdate(
                Account("viewer", "Alex Urban", "", "viewer-token", "refresh", Long.MAX_VALUE, 0L),
                setActive = true,
            )
        }
    }

    @After
    fun stop() = server.stop()

    @OptIn(ExperimentalComposeUiApi::class)
    private fun app() {
        val container = AppContainer(ctx, accounts)
        compose.setContent {
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
            ChinoTvTheme { ChinoTvNavHost(container) }
        }
        until("home is drawn") { focused() == "play" }
    }

    /** Runs the main thread's queue - what the server's answers bring back
     *  - until [done]. */
    private fun until(what: String, done: () -> Boolean) {
        runCatching {
            compose.waitUntil(10_000) {
                shadowOf(Looper.getMainLooper()).idle()
                done()
            }
        }.onFailure { throw AssertionError("$what: not in 10 s; the focus on ${runCatching { focused() }.getOrNull()}", it) }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun press(code: Int, times: Int = 1) = repeat(times) {
        for (action in listOf(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.ACTION_UP)) {
            compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, 0)) }
            compose.mainClock.advanceTimeBy(600)
            compose.waitForIdle()
        }
    }

    private fun focusedNodes(): List<SemanticsNode> =
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)).fetchSemanticsNodes()

    private fun focused(): String? = focusedNodes().singleOrNull()?.let { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
    }

    /** The rail's item marked current. */
    private fun current(): List<String> = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "current page"))
        .fetchSemanticsNodes().map { it.config[SemanticsProperties.ContentDescription].single() }

    /** From home's hero: Left opens the rail on home; [ups] Up or [downs]
     *  Down onto [item], then OK. */
    private fun open(item: String, ups: Int = 0, downs: Int = 0) {
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("home", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_UP, ups)
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN, downs)
        assertEquals(item, focused())
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
    }

    @Test
    fun `2_C7 search is reached from home by keys`() {
        app()
        open("search", ups = 1)
        until("search") { current() == listOf("search") }
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).assertExists()
    }

    @Test
    fun `2_C7 15_C7 the notifications are reached from home by keys, the bell says the unread count`() {
        app()
        until("the bell") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("notifications, 1 unread"))).fetchSemanticsNodes().isNotEmpty() }
        open("notifications, 1 unread", downs = 6)
        until("the notifications") { current() == listOf("notifications, 1 unread") && focused() != null && focused()!!.contains("A new title in the library") }
    }

    @Test
    fun `2_C7 settings is reached from home by keys`() {
        app()
        until("more on the rail") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("more"))).fetchSemanticsNodes().isNotEmpty() }
        open("settings", downs = 7)
        until("settings") { current() == listOf("settings") }
        compose.onNode(hasText("Auto-skip intros & recaps")).assertExists()
    }

    @Test
    fun `2_C7 2_C9 who's watching is reached from home by keys, by the avatar that says the account's name, and Back returns home`() {
        app()
        open("Alex Urban", ups = 2)
        until("who's watching") { compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isNotEmpty() }
        press(NativeKeyEvent.KEYCODE_BACK)
        until("home again") { focused() != null && current() == listOf("home") }
        assertTrue("who's watching is gone", compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isEmpty())
        assertFalse(compose.activity.isFinishing)
    }

    @Test
    fun `2_C7 Q8 who's watching opened from settings returns to settings on Back, not home`() {
        app()
        until("more on the rail") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("more"))).fetchSemanticsNodes().isNotEmpty() }
        open("settings", downs = 7)
        until("settings") { current() == listOf("settings") && focused() != null }
        // Settings' rail, from settings up to the avatar at its top.
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("settings", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_UP, 9)
        assertEquals("Alex Urban", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        until("who's watching") { compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isNotEmpty() }
        press(NativeKeyEvent.KEYCODE_BACK)
        until("settings again") { focused() != null && current() == listOf("settings") }
        assertTrue("who's watching is gone", compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `2_C7 Q8 who's watching opened from more returns to more on Back, not home`() {
        app()
        until("more on the rail") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("more"))).fetchSemanticsNodes().isNotEmpty() }
        open("more", downs = 5)
        until("more, its first page focused") { current() == listOf("more") && focused() == "discover · Sample addon" }
        // More's rail, from more up to the avatar at its top.
        press(NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("more", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_UP, 7)
        assertEquals("Alex Urban", focused())
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        until("who's watching") { compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isNotEmpty() }
        press(NativeKeyEvent.KEYCODE_BACK)
        until("more again") { focused() != null && current() == listOf("more") }
        assertTrue("who's watching is gone", compose.onAllNodes(hasText("who's watching?")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `2_C7 19_5_5 more and an addon's page are reached from home by keys`() {
        app()
        until("more on the rail") { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("more"))).fetchSemanticsNodes().isNotEmpty() }
        open("more", downs = 5)
        until("more, its first page focused") { current() == listOf("more") && focused() == "discover · Sample addon" }
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        until("the addon's page") { compose.onAllNodes(hasText("new open films")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("more"), current())
    }
}
