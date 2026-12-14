package cloud.nalet.chino.tv.ui.onboarding

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.ServerConfigStore
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import cloud.nalet.chino.tv.ui.theme.ShellScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 3.3.3: connect to a server with the remote. The field has the focus as
 * the screen opens and the keyboard stays away; OK on the field asks for the
 * keyboard; DOWN goes to connect once an address is typed, and stays on the
 * field while there is none.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class ConnectWithTheRemoteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** How often the screen asked for the keyboard. */
    private var asked = 0

    private val counting = object : SoftwareKeyboardController {
        override fun show() { asked++ }
        override fun hide() {}
    }

    private fun show() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = ServerSetupViewModel(store = ServerConfigStore(ctx), presetUrl = "", forgetAccount = {})
        compose.setContent {
            ChinoTvTheme {
                Remote()
                CompositionLocalProvider(LocalSoftwareKeyboardController provides counting) {
                    ShellScreen { ServerSetupScreen(viewModel = vm, onConnected = {}) }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The field takes text: an editable field brings the keyboard up as
     *  it takes the focus, a read-only one leaves it away. */
    private fun editable() = compose.onAllNodes(field and hasSetTextAction()).fetchSemanticsNodes().size == 1

    private fun press(code: Int) {
        compose.onNode(isFocused()).performKeyPress(KeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_DOWN, code)))
        compose.onNode(isFocused()).performKeyPress(KeyEvent(NativeKeyEvent(NativeKeyEvent.ACTION_UP, code)))
        compose.waitForIdle()
    }

    private val field = hasTestTag(SERVER_ADDRESS_TAG)

    private val connect = hasClickAction() and hasAnyDescendant(hasText("connect"))

    @Test
    fun `the field has the focus as the screen opens, the keyboard stays away`() {
        show()
        compose.onNode(field).assertIsFocused()
        assertFalse("the field can be typed in, so the keyboard comes up by itself", editable())
        assertEquals(0, asked)
    }

    @Test
    fun `OK on the field asks for the keyboard`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("OK did not ask for the keyboard", 1, asked)
        assertTrue(editable())
        compose.onNode(field).assertIsFocused()
    }

    @Test
    fun `DOWN with an address goes to connect`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNode(field).performTextInput("media.example.com")
        compose.waitForIdle()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(connect, useUnmergedTree = true).assertIsFocused()
    }

    @Test
    fun `back on the field from connect the keyboard waits for OK again`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_CENTER)
        compose.onNode(field).performTextInput("media.example.com")
        compose.waitForIdle()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(connect, useUnmergedTree = true).assertIsFocused()
        press(NativeKeyEvent.KEYCODE_DPAD_UP)
        compose.onNode(field).assertIsFocused()
        assertFalse("the keyboard would come up by itself", editable())
        assertEquals(1, asked)
    }

    @Test
    fun `DOWN without an address stays on the field`() {
        show()
        press(NativeKeyEvent.KEYCODE_DPAD_DOWN)
        compose.onNode(field).assertIsFocused()
    }

    /** The remote's input: a TV is in keyboard mode. */
    @OptIn(ExperimentalComposeUiApi::class)
    @androidx.compose.runtime.Composable
    private fun Remote() {
        val inputMode = LocalInputModeManager.current
        LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    }
}
