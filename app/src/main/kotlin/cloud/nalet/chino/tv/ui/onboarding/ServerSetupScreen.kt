package cloud.nalet.chino.tv.ui.onboarding

import cloud.nalet.chino.tv.ui.theme.ChinoFg
import cloud.nalet.chino.tv.ui.theme.ChinoPage
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cloud.nalet.chino.tv.ui.theme.LogoMark
import cloud.nalet.chino.tv.ui.theme.ChinoButton
import cloud.nalet.chino.tv.ui.theme.ChinoFocus
import cloud.nalet.chino.tv.ui.theme.FocusKind
import cloud.nalet.chino.tv.ui.theme.focusStyle
import cloud.nalet.chino.tv.ui.theme.rememberItemFocus
import cloud.nalet.chino.tv.ui.theme.ChinoAccent
import cloud.nalet.chino.tv.ui.theme.ChinoBg
import cloud.nalet.chino.tv.ui.theme.ChinoDim
import cloud.nalet.chino.tv.ui.theme.ChinoText
import cloud.nalet.chino.tv.ui.theme.ChinoBorder
import cloud.nalet.chino.tv.ui.theme.ChinoMuted
import cloud.nalet.chino.tv.ui.theme.ChinoSurface

/**
 * First-run "connect to a server" screen for the neutral self-host client.
 * The user types their server address (on-screen keyboard), or one-taps the
 * build-flavor preset / a recent. On submit the VM probes the server and, on
 * success, persists the config and advances to device-flow sign-in.
 */
@Composable
fun ServerSetupScreen(
    viewModel: ServerSetupViewModel,
    onConnected: () -> Unit,
    /** Settings "Change server" back-out. Null on the first-run path (there's
     *  nowhere to cancel to). */
    onCancel: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsState()
    val recents by viewModel.recents.collectAsState()
    var url by remember { mutableStateOf(viewModel.prefillUrl) }

    LaunchedEffect(state) {
        if (state is ServerSetupState.Done) onConnected()
    }

    val probing = state is ServerSetupState.Probing
    val connectFocus = remember { FocusRequester() }

    ChinoPage {
        // Centred on the screen, which the shell lays out edge to edge.
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.width(640.dp),
            ) {
                LogoMark(sizeDp = 56)
                // The screen's heading: chrome, in the mono face, lowercase.
                Text(
                    text = serverSetupHeading(viewModel.changeServer),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ChinoFg,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                // The design system's field: its label over the input, its
                // hint under it (figure 3.4).
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(text = SERVER_ADDRESS_LABEL, color = ChinoText, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    UrlField(
                        value = url,
                        onChange = { url = it },
                        onSubmit = { viewModel.connect(url) },
                        enabled = !probing,
                        // DOWN goes to connect once it can be pressed (3.3.3).
                        down = connectFocus.takeIf { !probing && url.isNotBlank() },
                    )
                    Text(text = SERVER_ADDRESS_HINT, color = ChinoMuted, fontSize = 13.sp)
                }

                // connect, the screen's one primary button.
                ChinoButton(
                    onClick = { viewModel.connect(url) },
                    enabled = !probing && url.isNotBlank(),
                    // The design system's large button: 42 dp high (figure 3.4).
                    // With no address it can't be pressed, nor take the
                    // focus: DOWN from the field goes past it.
                    modifier = Modifier.fillMaxWidth().height(CONNECT_HEIGHT).focusRequester(connectFocus)
                        .focusProperties { canFocus = url.isNotBlank() },
                    container = ChinoAccent,
                    content = ChinoBg,
                    filled = true,
                ) {
                    // Its name in the middle, as the design system's button
                    // across the width has it.
                    Text(
                        text = if (probing) "connecting…" else "connect",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (viewModel.presetUrl.isNotBlank() && url.trim() != viewModel.presetUrl) {
                    ChinoButton(
                        onClick = {
                            url = viewModel.presetUrl
                            viewModel.connect(viewModel.presetUrl)
                        },
                        enabled = !probing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "use ${viewModel.presetUrl.substringAfter("://")}")
                    }
                }

                (state as? ServerSetupState.Error)?.let {
                    Text(
                        text = it.message,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center,
                    )
                }

                if (recents.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(text = "recent", style = MaterialTheme.typography.titleSmall, color = ChinoMuted, fontSize = 14.sp)
                        recents.forEach { r ->
                            ChinoButton(
                                onClick = { url = r; viewModel.connect(r) },
                                enabled = !probing,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = r.substringAfter("://"))
                            }
                        }
                    }
                }

                // Change-server back-out — only on the Settings entry path.
                if (onCancel != null) {
                    ChinoButton(
                        onClick = onCancel,
                        enabled = !probing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(text = "cancel")
                    }
                }
            }
        }
    }
}

/** The server screen's heading: "change server" from Settings, "connect to
 *  a server" on the first run (figure 3.4). */
internal fun serverSetupHeading(changeServer: Boolean): String =
    if (changeServer) "change server" else "connect to a server"

/** The field's label, its hint, and the example it shows until something is
 *  typed (section 3.3.3). */
internal const val SERVER_ADDRESS_LABEL = "Server address"
internal const val SERVER_ADDRESS_HINT = "The app adds https:// when you leave it out."
internal const val SERVER_ADDRESS_PLACEHOLDER = "media.example.com"

/** connect's height, the design system's large button's. */
internal val CONNECT_HEIGHT = 42.dp

/** The server address field, for a test. */
internal const val SERVER_ADDRESS_TAG = "server-address"

@Composable
private fun UrlField(
    value: String,
    onChange: (String) -> Unit,
    onSubmit: () -> Unit,
    enabled: Boolean,
    /** Where DOWN goes: connect, once it can be pressed; null moves on to
     *  the next thing below that can be pressed (connect can't be then). */
    down: FocusRequester?,
) {
    // BasicTextField + styled wrapper — Compose for TV's TextField is still
    // alpha; mirrors the SearchScreen input. The field takes the focus as the
    // screen opens without the keyboard; OK opens the keyboard, its "Go" key
    // connects (3.3.3).
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Read only until OK is pressed on it: a text field that can be edited
    // brings the keyboard up as it takes the focus.
    var typing by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    // The text and where the cursor is: a letter typed before OK goes at
    // the end, the cursor after it.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    // OK, a click (a screen reader's, a pointer's) and a tap all make it
    // typeable and ask for the keyboard.
    val startTyping = {
        typing = true
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    // The field takes the focus style as a row does: its frame follows the
    // text field's focus.
    val focus = rememberItemFocus()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .focusStyle(focus, FocusKind.Row, surface = ChinoSurface)
            .border(1.dp, ChinoBorder, RectangleShape)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            BasicTextField(
                value = field,
                onValueChange = {
                    field = it
                    if (it.text != value) onChange(it.text)
                },
                singleLine = true,
                enabled = enabled,
                readOnly = !typing,
                textStyle = TextStyle(color = ChinoFg, fontSize = 16.sp),
                cursorBrush = SolidColor(ChinoAccent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    // The remote's keys before the text field takes them: OK
                    // asks for the keyboard, DOWN goes to connect or stays.
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            // Enter while typing is a keyboard's own: it connects.
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter ->
                                if (typing && e.key != Key.DirectionCenter) {
                                    false
                                } else {
                                    startTyping()
                                    true
                                }
                            Key.DirectionDown -> {
                                if (down != null) {
                                    runCatching { down.requestFocus() }
                                } else {
                                    focusManager.moveFocus(FocusDirection.Down)
                                }
                                true
                            }
                            else -> {
                                // A letter on a keyboard before OK starts the
                                // typing, the letter kept.
                                val c = e.nativeKeyEvent.unicodeChar
                                if (!typing && c != 0 && !Character.isISOControl(c)) {
                                    typing = true
                                    val text = value + String(Character.toChars(c))
                                    field = TextFieldValue(text, TextRange(text.length))
                                    onChange(text)
                                    true
                                } else {
                                    false
                                }
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) startTyping()
                        }
                    }
                    .semantics { onClick { startTyping(); true } }
                    // Back to read only as the focus leaves it: coming back
                    // from connect, the keyboard waits for OK again.
                    .onFocusChanged { if (!it.isFocused) typing = false }
                    .testTag(SERVER_ADDRESS_TAG)
                    .focusRequester(focusRequester),
            )
            if (value.isEmpty()) {
                Text(
                    // An example, in the dim colour of a placeholder - no
                    // operator's address on the store build.
                    text = SERVER_ADDRESS_PLACEHOLDER,
                    color = ChinoFocus.text(ChinoDim, focus.focused),
                    fontSize = 16.sp,
                )
            }
        }
    }
}
