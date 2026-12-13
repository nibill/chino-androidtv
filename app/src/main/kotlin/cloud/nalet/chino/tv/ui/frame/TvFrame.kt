package cloud.nalet.chino.tv.ui.frame

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.addons.LocalAddonMore
import cloud.nalet.chino.tv.ui.addons.morePagesOffered
import cloud.nalet.chino.tv.ui.notices.NoticesBell
import cloud.nalet.chino.tv.ui.notices.railBell
import cloud.nalet.chino.tv.ui.theme.HeldFocus
import cloud.nalet.chino.tv.ui.theme.ReturnFocus
import cloud.nalet.chino.tv.ui.theme.holdsFocus

/*
 * The frame of the TV's screens (docs/chino, the frame, 2.5; 2.C7): one for
 * every screen that has it - home, movies, shows, the watchlist, search, the
 * notices, settings and the account page, a person's page, more and an
 * addon's pages. Each screen says which of the rail's items is the one it is
 * ([RailItem]) and where the items lead ([FrameNav]); the frame draws the
 * rail at the screen's left edge and the page beside it. There is no top
 * bar: search, the bell and the avatar are the rail's.
 */

/** The items of the TV's rail, in its order (2.5): the avatar at its top,
 *  then search and the five views; more, notifications and settings at its
 *  foot. */
enum class RailItem { Avatar, Search, Home, Movies, Shows, Watchlist, Zap, More, Notifications, Settings }

/** Where the rail's items lead. Each view and settings is given, so that no
 *  item of a screen's rail leads nowhere: on its own item a screen gives
 *  what OK there does. */
class FrameNav(
    val onHome: () -> Unit,
    val onMovies: () -> Unit,
    val onSeries: () -> Unit,
    val onWatchlist: () -> Unit,
    val onZap: () -> Unit,
    val onSettings: () -> Unit,
    val onSearch: () -> Unit = {},
    val onAccountClick: () -> Unit = {},
    val noticesBell: NoticesBell? = null,
)

/**
 * A screen in the frame: the rail with [current] the item of the screen -
 * none for a screen that is no item's (a person's page) - leading where
 * [nav] says, [activeAccount]'s avatar at its top and the bell where the
 * person's notices answer; the screen's [content] beside it, and its
 * [overlay] - a dialog, the card's menu - over both. [railFocus] is on the
 * item the rail opens onto; [railEntry] is the rail's way in for a control
 * whose Left is set to it, as a fresh Left from the page's edge.
 *
 * The screen's focus is kept by [held] (2.11), over the whole screen, its
 * overlay too. Unless the screen gives the focus itself ([givesFocus]
 * false), the frame gives it as the screen arrives and each time what the
 * page [shows] changes - its loading, an error, its content: while it is
 * [loading], to the rail, which opens - there is nothing else to take it -
 * and once it is drawn, to what opened a screen it comes back from
 * ([back]), else to [pageFocus], else to the page's first item; each
 * only while the person hasn't moved the focus meanwhile. Where the page
 * has nothing to take it, the rail keeps it. [pageFocus] is also where OK on the current item
 * starts the view over. While a layer of the overlay has the focus, the
 * frame gives it nowhere else.
 *
 * Who's watching, opened by the avatar, comes back to the item of [back]
 * the rail was opened from, the rail closed, as from what that item opened
 * itself.
 */
@Composable
fun TvFrame(
    current: RailItem?,
    nav: FrameNav,
    activeAccount: Account?,
    held: HeldFocus,
    modifier: Modifier = Modifier,
    railFocus: FocusRequester = remember { FocusRequester() },
    pageFocus: FocusRequester? = null,
    loading: Boolean = false,
    shows: Any? = null,
    back: ReturnFocus? = null,
    givesFocus: Boolean = true,
    railEntry: FocusRequester = remember { FocusRequester() },
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val onMore = LocalAddonMore.current
    val notices = nav.noticesBell
    val bell = if (notices != null && activeAccount != null) railBell(notices, activeAccount) else null
    val page = remember { FocusRequester() }
    val layer = remember { FrameLayer() }
    if (givesFocus) {
        LaunchedEffect(loading, shows) {
            if (layer.held) return@LaunchedEffect
            if (loading) {
                held.give(railFocus)
            } else if (back?.restore() != true && (pageFocus == null || !held.give(pageFocus))) {
                held.give(page)
            }
        }
    }
    RailFrame(
        current = current,
        account = activeAccount,
        bell = bell,
        moreShown = onMore != null && morePagesOffered(),
        onItem = { item ->
            when (item) {
                RailItem.Avatar -> {
                    back?.opensFromRail()
                    nav.onAccountClick()
                }
                RailItem.Search -> nav.onSearch()
                RailItem.Home -> nav.onHome()
                RailItem.Movies -> nav.onMovies()
                RailItem.Shows -> nav.onSeries()
                RailItem.Watchlist -> nav.onWatchlist()
                RailItem.Zap -> nav.onZap()
                RailItem.More -> onMore?.invoke()
                RailItem.Notifications -> notices?.open?.invoke()
                RailItem.Settings -> nav.onSettings()
            }
        },
        modifier = modifier.holdsFocus(held),
        railFocus = railFocus,
        pageFirst = pageFocus,
        page = page,
        railEntry = railEntry,
        layer = layer,
        onLeftFromPage = { back?.leavesPage() },
        overlay = overlay,
        content = content,
    )
}
