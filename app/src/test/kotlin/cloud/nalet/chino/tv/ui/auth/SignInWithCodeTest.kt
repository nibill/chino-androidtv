package cloud.nalet.chino.tv.ui.auth

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import cloud.nalet.chino.tv.data.auth.DeviceAuthorization
import cloud.nalet.chino.tv.ui.navigation.serverName
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 3.C7, figure 3.7: sign in with a code on a TV - headed "sign in to" and the
 * server's name; "Scan this with your phone's camera, or open", the address
 * without its https://, "on a phone or a computer and enter", the code a
 * letter to a box; the loader with "Waiting for you to sign in…"; and
 * **change server**, which has the focus. Opened from who's watching to add
 * an account, the screen has no change server.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class SignInWithCodeTest {
    @get:Rule val compose = createComposeRule()

    private val waiting = AuthUiState.WaitingForUser(
        DeviceAuthorization(
            deviceCode = "device-1",
            userCode = "WDJB-MJHT",
            verificationUri = "https://auth.example.com/device",
            verificationUriComplete = "https://auth.example.com/device?user_code=WDJB-MJHT",
            expiresIn = 600,
        ),
    )

    private fun show(state: AuthUiState, changeServer: (() -> Unit)?) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            ChinoTvTheme {
                Remote()
                SignInContent(state = state, serverName = "media.example.com", onRetry = {}, onChangeServer = changeServer)
            }
        }
        // The loader turns for ever: the clock moves by hand.
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun count(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun `3_C7 the words of figure 3_7`() {
        show(waiting, changeServer = {})
        for (words in listOf(
            "sign in to media.example.com",
            "Scan this with your phone's camera, or open",
            "on a phone or a computer and enter",
            "Waiting for you to sign in…",
            "change server",
        )) {
            assertEquals(words, 1, count(hasText(words)))
        }
        for (gone in listOf("Connect your Chino account", "Scan with your phone — or visit:", "and enter this code:", "Waiting for confirmation…")) {
            assertEquals(gone, 0, count(hasText(gone)))
        }
    }

    @Test
    fun `3_C7 the address without its https`() {
        show(waiting, changeServer = {})
        assertEquals(1, count(hasText("auth.example.com/device")))
        assertEquals(0, count(hasText("https://", substring = true)))
        assertEquals("auth.example.com/device", addressToType("https://auth.example.com/device"))
        // In whatever case the server writes it.
        assertEquals("auth.example.com/device", addressToType("HTTPS://auth.example.com/device"))
        assertEquals("auth.example.com/device", addressToType("Https://auth.example.com/device"))
        // Only its https://: another scheme stays, as it is needed to type it.
        assertEquals("http://auth.example.com/device", addressToType("http://auth.example.com/device"))
    }

    @Test
    fun `3_C7 the code one letter to a box, the dash in none`() {
        show(waiting, changeServer = {})
        assertEquals(8, count(hasTestTag(CODE_BOX_TAG)))
        for (letter in "WDJBMJHT".toSet()) {
            assertEquals(
                "$letter in its boxes",
                "WDJBMJHT".count { it == letter },
                count(hasText(letter.toString()) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag(CODE_BOX_TAG))),
            )
        }
        assertEquals(0, count(hasText("-") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag(CODE_BOX_TAG))))
        assertEquals(1, count(hasText("-")))
    }

    @Test
    fun `3_C7 change server has the focus while the code waits`() {
        show(waiting, changeServer = {})
        compose.mainClock.advanceTimeBy(500)
        assertEquals(1, count(isFocused() and hasClickAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("change server"))))
    }

    @Test
    fun `3_C7 opened from who's watching it has no change server`() {
        show(waiting, changeServer = null)
        assertEquals(0, count(hasText("change server")))
    }

    @Test
    fun `3_C24 the server's name is the host of its address, with a port that isn't the default`() {
        assertEquals("media.example.com", serverName("https://media.example.com"))
        assertEquals("media.example.com", serverName("https://media.example.com/api/"))
        assertEquals("media.example.com:8443", serverName("https://media.example.com:8443"))
        assertEquals("media.example.com:8443", serverName("https://media.example.com:8443/api"))
        assertEquals("media.example.com", serverName("https://media.example.com:443/api"))
        assertEquals("media.example.com", serverName("http://media.example.com:80"))
        assertEquals("media.example.com:8080", serverName("http://media.example.com:8080/api"))
        assertEquals("media.example.com:80", serverName("https://media.example.com:80"))
    }

    @Test
    fun `3_C25 after a code that failed try again has the focus and change server stays under it`() {
        show(AuthUiState.Error("The code expired."), changeServer = {})
        compose.mainClock.advanceTimeBy(500)
        val retry = isFocused() and hasClickAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("try again"))
        assertEquals(1, count(retry))
        assertEquals(0, count(isFocused() and androidx.compose.ui.test.hasAnyDescendant(hasText("change server"))))
        val retryBottom = compose.onNode(hasText("try again"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom
        val changeTop = compose.onNode(hasText("change server"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        assertTrue("change server ($changeTop) under try again ($retryBottom)", changeTop >= retryBottom)
    }

    /** The remote's input: a TV is in keyboard mode. */
    @OptIn(ExperimentalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }
}
