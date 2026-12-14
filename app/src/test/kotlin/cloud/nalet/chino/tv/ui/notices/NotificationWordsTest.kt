package cloud.nalet.chino.tv.ui.notices

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.NoticesRepository
import cloud.nalet.chino.tv.data.api.AccountBearers
import cloud.nalet.chino.tv.data.api.ChinoApi
import cloud.nalet.chino.tv.data.api.RetrofitFactory
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import cloud.nalet.chino.tv.ui.addons.STATE_PICTURE_TAG
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.ShellScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 15.C1 and 15.C2: the notifications screen on a TV in the words of section
 * 15.9 - its heading "notifications", "open title" on one about a title,
 * "unread" before an unread one's title for a screen reader, its delete
 * "delete notification: …" - and with nothing in it, the design system's
 * empty state "no notifications yet", with nothing under it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class NotificationWordsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun api(notices: String): ChinoApi = RetrofitFactory.retrofit(
        "https://media.example.com/api/",
        RetrofitFactory.httpClient(
            tokenProvider = { "tok-1" },
            forceRefresh = { null },
            accounts = object : AccountBearers {
                override fun tokenOf(accountId: String): String? = "tok-1"
                override fun forceRefreshOf(accountId: String): String? = null
            },
        ).addInterceptor { chain ->
            val request = chain.request()
            val (status, body) = when {
                request.method == "GET" && request.url.encodedPath == "/api/v1/notices" -> 200 to notices
                request.method == "POST" -> 200 to """{"unread":0}"""
                else -> 404 to """{"error":"not_found"}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("fake")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build(),
    ).create(ChinoApi::class.java)

    private fun notice(id: String, title: String, itemId: String = "", readAt: String? = null, link: String = "") =
        """{"id":"$id","addon":"subtitles","addonTitle":"subtitles","addonIcon":"puzzle","title":"$title","body":"",""" +
            """"link":"$link","itemId":"$itemId","createdAt":"2026-12-10T22:56:08Z",""" +
            """"readAt":${readAt?.let { "\"$it\"" } ?: "null"}}"""

    private fun show(vararg notices: String) {
        val unread = notices.count { it.contains("\"readAt\":null") }
        val raw = """{"notices":[${notices.joinToString(",")}],"unread":$unread,"available":true}"""
        val repository = NoticesRepository(api = { api(raw) }, activeAccount = { "u-1" })
        runBlocking { repository.refresh("u-1") }
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = NoticesViewModel(repository, CoroutineScope(SupervisorJob() + Dispatchers.IO), Telemetry(ctx) { null })
        val account = Account("u-1", "Viewer", "", "tok-1", null, Long.MAX_VALUE, 0)
        compose.setContent {
            ChinoTvTheme {
                Remote()
                ShellScreen {
                    NoticesScreen(viewModel = viewModel, onItemSelected = {}, onZapNav = {}, activeAccount = account)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun count(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `15_C1 the heading, open title, unread and delete in the words of 15_9`() {
        show(
            notice("00000001-0000-4000-8000-000000000001", "German subtitles are ready", itemId = "item-1"),
            notice("00000002-0000-4000-8000-000000000002", "A note read before", readAt = "2026-12-11T08:00:00Z"),
        )
        assertEquals(1, count(hasText("notifications")))
        assertEquals(0, count(hasText("notices")))
        assertEquals("one about a title leads to it", 1, count(hasText("open title")))
        assertEquals(0, count(hasText("Open")))
        // A screen reader hears "unread", then the title once; no "·".
        val heard = heard()
        assertEquals("unread once, for the unread one alone", 1, heard.count { it == "unread" })
        assertEquals("the title once", 1, heard.count { it == "German subtitles are ready" })
        assertEquals(
            "unread right before its title",
            heard.indexOf("unread") + 1,
            heard.indexOf("German subtitles are ready"),
        )
        assertEquals("a read one's title once", 1, heard.count { it == "A note read before" })
        assertEquals("nothing unread before a read one", false, heard.getOrNull(heard.indexOf("A note read before") - 1) == "unread")
        assertEquals(0, count(hasContentDescription("unread German subtitles are ready")))
        assertEquals("the dot between sender and age is not read", 0, heard.count { it.contains("·") })
        assertEquals(1, count(hasContentDescription("delete notification: German subtitles are ready")))
        assertEquals(1, count(hasContentDescription("delete notification: A note read before")))
        assertEquals(0, count(hasContentDescription("Delete notice", substring = true)))
    }

    @Test
    fun `15_C14 a link to the outside is shown without words under it`() {
        show(
            notice("00000003-0000-4000-8000-000000000003", "Read more outside", link = "https://example.org/more"),
        )
        assertEquals(1, count(hasText("Read more outside")))
        assertEquals(0, count(hasText("open title")))
        assertEquals(0, count(hasText("open page")))
        assertEquals(0, count(hasText("open link")))
    }

    /** What a screen reader goes through, in order: each node's words. */
    private fun heard(): List<String> =
        compose.onAllNodes(androidx.compose.ui.test.isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { root -> walk(root) }

    private fun walk(node: androidx.compose.ui.semantics.SemanticsNode): List<String> {
        val own = node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty() +
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().map { it.text }
        return own + node.children.flatMap { walk(it) }
    }

    @Test
    fun `15_C2 nothing yet is the design system's empty state, with nothing under it`() {
        show()
        assertEquals(1, count(hasText("no notifications yet")))
        assertEquals(1, compose.onAllNodes(androidx.compose.ui.test.hasTestTag(STATE_PICTURE_TAG)).fetchSemanticsNodes().size)
        assertEquals(0, count(hasText("No notices", substring = true)))
        assertEquals(0, count(hasText("An addon you use", substring = true)))
        // Nothing unread: no mark all read beside the heading.
        assertTrue(count(hasText("mark all read")) == 0)
    }

    /** The remote's input: a TV is in keyboard mode. */
    @OptIn(ExperimentalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }
}
