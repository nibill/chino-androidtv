package cloud.nalet.chino.tv.ui.notices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import cloud.nalet.chino.tv.data.NOTICE_POLL_MS
import cloud.nalet.chino.tv.data.NoticesRepository
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.frame.RailBell
import kotlinx.coroutines.delay

/** What the bell on the rail needs: the person's notices and the way to the
 *  Notices screen. The NavHost makes one and hands it to every framed
 *  screen - all of which exist only once an account is signed in. */
class NoticesBell(
    val notices: NoticesRepository,
    val open: () -> Unit,
)

/**
 * The bell on the rail: the signed-in person's unread notices, counted where
 * they look first, opening the Notices screen. While its screen is shown it
 * asks for their notices - now, every minute, and again when the app comes
 * back to the foreground - and it shows only once portal-api answered for
 * them: with `available` false there is no bell (null). Nothing waits for
 * it: the asking runs off the main thread, and a failed ask changes nothing.
 */
@Composable
internal fun railBell(bell: NoticesBell, account: Account): RailBell? {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(bell.notices, account.id, lifecycle) {
        // STARTED: while this screen is the one shown and the app is in
        // front; it starts over (and asks at once) when either comes back.
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                bell.notices.refresh(account.id)
                delay(NOTICE_POLL_MS)
            }
        }
    }
    val state by bell.notices.state.collectAsState()
    return if (state.showsFor(account.id)) RailBell(state.list.unread) else null
}
