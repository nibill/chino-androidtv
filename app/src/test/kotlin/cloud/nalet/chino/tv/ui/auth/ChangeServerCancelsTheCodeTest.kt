package cloud.nalet.chino.tv.ui.auth

import android.content.Context
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.LocalServer
import cloud.nalet.chino.tv.data.auth.AccountStore
import cloud.nalet.chino.tv.data.auth.OidcDeviceClient
import cloud.nalet.chino.tv.data.telemetry.Telemetry
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 3.4.3: change server leaves the code behind. Once it is pressed, the app
 * asks the sign-in about the code no more, so a code confirmed on a phone
 * afterwards signs nobody in on this TV.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class ChangeServerCancelsTheCodeTest {
    @get:Rule val compose = createComposeRule()

    /** The sign-in: a code, then "not yet" to every ask about it. */
    private val signIn = LocalServer { method, path ->
        when {
            method == "POST" && path.endsWith("/device") ->
                200 to """{"device_code":"device-1","user_code":"WDJB-MJHT",""" +
                    """"verification_uri":"https://auth.example.com/device","expires_in":600,"interval":1}"""
            method == "POST" && path.endsWith("/token") -> 400 to """{"error":"authorization_pending"}"""
            else -> null
        }
    }

    @After fun stop() = signIn.stop()

    private fun tokenAsks() = signIn.seen.count { it.endsWith("/token") }

    @Test
    fun `change server stops asking about the code`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val accounts = AccountStore(
            ctx.getSharedPreferences("change-server-cancels-test", Context.MODE_PRIVATE).also { it.edit().clear().commit() },
        )
        val vm = AuthViewModel(
            OidcDeviceClient(
                deviceAuthEndpoint = "${signIn.origin}/device",
                tokenEndpoint = "${signIn.origin}/token",
                userinfoEndpoint = "${signIn.origin}/userinfo",
                clientId = "chino",
            ),
            accounts,
            Telemetry(ctx) { null },
        )
        var changed = 0
        compose.setContent {
            ChinoTvTheme {
                DeviceCodeScreen(viewModel = vm, onAuthenticated = {}, serverName = "media.example.com", onChangeServer = { changed++ })
            }
        }
        // The code shows, and the app asks about it every second.
        compose.waitUntil(10_000) { vm.state.value is AuthUiState.WaitingForUser }
        compose.waitUntil(10_000) { tokenAsks() >= 1 }

        compose.onNode(hasClickAction() and hasAnyDescendant(hasText("change server")), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, changed)
        assertEquals(AuthUiState.Idle, vm.state.value)

        // An ask already on its way may still land; none after it.
        Thread.sleep(500)
        val asked = tokenAsks()
        Thread.sleep(2_500)
        compose.waitForIdle()
        assertTrue("asked about the code after change server: $asked, then ${tokenAsks()}", tokenAsks() == asked)
        assertEquals(AuthUiState.Idle, vm.state.value)
    }
}
