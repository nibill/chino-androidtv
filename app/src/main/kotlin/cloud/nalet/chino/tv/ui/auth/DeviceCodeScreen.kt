package cloud.nalet.chino.tv.ui.auth

import cloud.nalet.chino.tv.ui.theme.ChinoPage
import cloud.nalet.chino.tv.ui.theme.ChinoAccent
import cloud.nalet.chino.tv.ui.theme.ChinoMuted
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cloud.nalet.chino.tv.ui.theme.ChinoButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cloud.nalet.chino.tv.R
import cloud.nalet.chino.tv.data.auth.DeviceAuthorization
import cloud.nalet.chino.tv.ui.theme.ChinoDim
import cloud.nalet.chino.tv.ui.theme.ChinoFg
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag

@Composable
fun DeviceCodeScreen(
    viewModel: AuthViewModel,
    /** Signed in: the account that is active now. */
    onAuthenticated: (accountId: String) -> Unit,
    /** The server's name, after "sign in to" in the heading. */
    serverName: String = "",
    /** **change server**: back to connect to a server. Null where the screen
     *  opened from who's watching to add an account (section 3.4.3): there it
     *  has no change server, and BACK goes back to who's watching. */
    onChangeServer: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) {
        // Reset on (re)entry so a stale Authenticated/Error state from a
        // prior visit doesn't short-circuit the QR. Then start() fires
        // afresh. Without this, after the user adds Account A and the
        // host pops back to AUTH later for re-login, the Authenticated
        // state would still be cached and onAuthenticated() would fire
        // immediately for the WRONG account.
        viewModel.reset()
        viewModel.start()
    }
    LaunchedEffect(state) {
        (state as? AuthUiState.Authenticated)?.let { onAuthenticated(it.accountId) }
    }

    SignInContent(
        state = state,
        serverName = serverName,
        onRetry = { viewModel.start() },
        onChangeServer = onChangeServer?.let { go ->
            {
                // The code asked for is this server's: no more asking after it.
                viewModel.cancel()
                go()
            }
        },
    )
}

/** Sign in on a TV as [state] has it: the heading with [serverName], the
 *  codes, their failure with try again ([onRetry]), and change server where
 *  [onChangeServer] is given. */
@Composable
internal fun SignInContent(
    state: AuthUiState,
    serverName: String,
    onRetry: () -> Unit,
    onChangeServer: (() -> Unit)?,
) {
    ChinoPage {
        // Centred on the screen, which the shell lays out edge to edge.
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // The screen's heading: chrome, in the mono face, lowercase,
                // as connect to a server's.
                Text(
                    text = stringResource(R.string.auth_title, serverName),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ChinoFg,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
                // Crossfade the {Idle/Starting placeholder, QR, Error} states
                // so the user doesn't see a hard pop from the dot to the full
                // QR arrangement. Authenticated case renders nothing — the
                // LaunchedEffect navigates away while the fade-out runs, so
                // the screen smoothly dims into the next route's mount.
                androidx.compose.animation.Crossfade(
                    targetState = state,
                    animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
                    label = "auth_state_crossfade",
                ) { s -> when (s) {
                    AuthUiState.Idle, AuthUiState.Starting -> {
                        // Subtle spinner instead of the static "…" — matches
                        // the loading affordance the user sees during playback
                        // prep, so the visual vocabulary across the app is
                        // consistent. The Crossfade hides the placeholder
                        // entirely once the QR arrives, no hard pop.
                        Box(
                            modifier = Modifier.size(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Spinner(sizeDp = 48, strokeDp = 4)
                        }
                    }
                    is AuthUiState.WaitingForUser -> SignInWithCode(s.authorization)
                    is AuthUiState.Authenticated -> {
                        // nav handled in LaunchedEffect; render an empty box
                        // so the Crossfade has something to dissolve into
                        // while navigation completes.
                        Box(modifier = Modifier.size(1.dp))
                    }
                    is AuthUiState.Error -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            // The reason only: try again is the button.
                            Text(
                                text = s.message,
                                color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center,
                            )
                            // After a code that failed, try again has the
                            // focus; change server stays under it (3.C25).
                            val retry = remember { FocusRequester() }
                            LaunchedEffect(s) {
                                withFrameNanos { }
                                runCatching { retry.requestFocus() }
                            }
                            ChinoButton(onClick = onRetry, modifier = Modifier.focusRequester(retry)) {
                                Text(text = stringResource(R.string.auth_retry))
                            }
                            // The server's code or status under details.
                            s.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.load_error_details),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = ChinoMuted,
                                    )
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ChinoMuted,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                } }
                if (onChangeServer != null) {
                    ChangeServerButton(
                        // The only thing to focus while the code waits, so it
                        // has the focus (figure 3.7).
                        takeFocus = state is AuthUiState.WaitingForUser,
                        onClick = onChangeServer,
                    )
                }
            }
        }
    }
}

/** The test tag of a box that holds one letter of the code. */
internal const val CODE_BOX_TAG = "sign-in-code-box"

private val HTTPS = Regex("^https://", RegexOption.IGNORE_CASE)

/** The address of the sign-in's page that takes codes, as the screen shows it
 *  to be typed on another device: without its https:// (figure 3.7). */
internal fun addressToType(verificationUri: String): String =
    verificationUri.trim().replaceFirst(HTTPS, "")

/**
 * Sign in with a code while it waits (figure 3.7): the picture code on the
 * left; on the right the sentence, the address without its https://, the
 * sentence that leads to the code, and the code a letter to a box; under them
 * the loader with "Waiting for you to sign in…".
 */
@Composable
internal fun SignInWithCode(authorization: DeviceAuthorization) {
    // The verification_uri_complete holds the code, so a scan opens the
    // sign-in with it filled in; the address and the code beside it are for
    // typing on another device.
    val qrPayload = authorization.verificationUriComplete ?: authorization.verificationUri
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(48.dp),
        ) {
            QrPanel(payload = qrPayload)
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.auth_qr_or),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = addressToType(authorization.verificationUri),
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.auth_enter_code),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CodeChips(code = authorization.userCode)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Spinner(sizeDp = 16, strokeDp = 2)
            Text(
                text = stringResource(R.string.auth_waiting),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** **change server**, the design system's standard button, with the focus
 *  where [takeFocus]. */
@Composable
private fun ChangeServerButton(takeFocus: Boolean, onClick: () -> Unit) {
    val requester = remember { FocusRequester() }
    LaunchedEffect(takeFocus) {
        if (takeFocus) {
            // A frame for the button to be placed first.
            withFrameNanos { }
            runCatching { requester.requestFocus() }
        }
    }
    ChinoButton(onClick = onClick, modifier = Modifier.focusRequester(requester)) {
        Text(text = stringResource(R.string.auth_change_server))
    }
}

/** The app's loader: a ring that turns, its arc in the accent. */
@Composable
private fun Spinner(sizeDp: Int, strokeDp: Int) {
    val infinite = androidx.compose.animation.core.rememberInfiniteTransition(label = "auth_spin")
    val rotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 900,
                easing = androidx.compose.animation.core.LinearEasing,
            ),
        ),
        label = "auth_spin_rotation",
    )
    androidx.compose.foundation.Canvas(modifier = Modifier.size(sizeDp.dp)) {
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
            width = strokeDp.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawArc(color = Color(0x33FFFFFF), startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
        drawArc(color = ChinoAccent, startAngle = rotation, sweepAngle = 270f, useCenter = false, style = stroke)
    }
}

@Composable
private fun QrPanel(payload: String) {
    // White-padded chip so the QR's quiet zone is fully white even against a
    // dark page bg — phone cameras struggle when the QR sits on near-black.
    Box(
        modifier = Modifier
            .clip(RectangleShape)
            .background(Color.White)
            .padding(12.dp),
    ) {
        Image(
            bitmap = rememberQrImage(text = payload, sizePx = 280),
            contentDescription = stringResource(R.string.auth_qr_description),
            modifier = Modifier.size(220.dp),
        )
    }
}

@Composable
private fun CodeChips(code: String) {
    // Each letter in a box of its own, large enough to read across the room;
    // a dash between the halves stands between the boxes, in none
    // (figure 3.7).
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        code.trim().forEach { c ->
            if (c == '-') {
                Text(text = "-", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = ChinoDim)
            } else {
                Surface(
                    shape = RectangleShape,
                    modifier = Modifier.size(width = 56.dp, height = 72.dp).testTag(CODE_BOX_TAG),
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = c.toString(),
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}
