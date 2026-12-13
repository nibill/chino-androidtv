package cloud.nalet.chino.tv.ui.frame

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import cloud.nalet.chino.tv.ui.addons.LocalAddonMore
import cloud.nalet.chino.tv.ui.addons.morePagesOffered
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.library.TvSideRail
import cloud.nalet.chino.tv.ui.library.TvTopBar
import cloud.nalet.chino.tv.ui.notices.NoticesBell

/*
 * The frame of the TV's screens (docs/chino, the frame, 2.5): one for every
 * screen that has it - home, movies, shows, the watchlist, search, the
 * notices, settings and the account page, a person's page, more and an
 * addon's pages. Each screen says which of the rail's items is the one it is
 * ([RailItem]) and where the items lead ([FrameNav]); the frame draws them.
 *
 * 2.C7 draws the rail anew here, in one place for all of them. Until then it
 * draws the rail and the top bar as each screen drew them itself.
 */

/** The items of the TV's rail, in its order (2.5): the avatar at its top,
 *  then search and the five views; more, notifications and settings at its
 *  foot. */
enum class RailItem { Avatar, Search, Home, Movies, Shows, Watchlist, Zap, More, Notifications, Settings }

/** Where the frame's items lead: the rail's, the top bar's. */
class FrameNav(
    val onHome: () -> Unit = {},
    val onMovies: () -> Unit = {},
    val onSeries: () -> Unit = {},
    val onWatchlist: () -> Unit = {},
    val onZap: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onAccountClick: () -> Unit = {},
    val noticesBell: NoticesBell? = null,
)

/**
 * A screen in the frame: the rail with [current] the item of the screen -
 * none for a screen that is no item's (a person's page) - leading where
 * [nav] says, and the screen's [content] beside it. [railFocus] is on the
 * current item, where the focus coming into the rail lands.
 *
 * Until 2.C7: the top bar over the content, with the search field
 * ([searchFocus], DOWN from it to [searchDownTarget]) or the search screen's
 * own field ([searchSlot]), the bell and [activeAccount]'s avatar.
 *
 * With [LocalTvRail] on, the new rail and its focus ([RailFrame]) in their
 * place, [pageFocus] the screen's first focus.
 */
@Composable
fun TvFrame(
    current: RailItem?,
    nav: FrameNav,
    activeAccount: Account?,
    modifier: Modifier = Modifier,
    railFocus: FocusRequester = remember { FocusRequester() },
    searchFocus: FocusRequester? = null,
    searchDownTarget: FocusRequester? = null,
    searchSlot: (@Composable () -> Unit)? = null,
    pageFocus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalTvRail.current) {
        val onMore = LocalAddonMore.current
        RailFrame(
            current = current,
            account = activeAccount,
            // The bell's count comes with the switch to the new rail.
            bell = null,
            moreShown = onMore != null && morePagesOffered(),
            onItem = { item ->
                when (item) {
                    RailItem.Avatar -> nav.onAccountClick()
                    RailItem.Search -> nav.onSearch()
                    RailItem.Home -> nav.onHome()
                    RailItem.Movies -> nav.onMovies()
                    RailItem.Shows -> nav.onSeries()
                    RailItem.Watchlist -> nav.onWatchlist()
                    RailItem.Zap -> nav.onZap()
                    RailItem.More -> onMore?.invoke()
                    RailItem.Notifications -> nav.noticesBell?.open?.invoke()
                    RailItem.Settings -> nav.onSettings()
                }
            },
            modifier = modifier,
            railFocus = railFocus,
            pageFirst = pageFocus,
            content = content,
        )
        return
    }
    Row(modifier = Modifier.fillMaxSize().then(modifier)) {
        TvSideRail(
            // The rail's own words for the screen it is on: a type that is
            // no item's marks none.
            activeType = when (current) {
                RailItem.Home, RailItem.Settings -> null
                RailItem.Movies -> "movie"
                RailItem.Shows -> "series"
                RailItem.Watchlist -> "watchlist"
                RailItem.More -> "addon"
                else -> "none"
            },
            onHome = nav.onHome,
            onMovies = nav.onMovies,
            onSeries = nav.onSeries,
            onSettings = nav.onSettings,
            settingsActive = current == RailItem.Settings,
            onZap = nav.onZap,
            onWatchlist = nav.onWatchlist,
            watchlistActive = current == RailItem.Watchlist,
            moreActive = current == RailItem.More,
            activeFocus = railFocus,
        )
        Column(modifier = Modifier.fillMaxHeight().weight(1f)) {
            TvTopBar(
                onSearch = nav.onSearch,
                noticesBell = nav.noticesBell,
                activeAccount = activeAccount,
                onAccountClick = nav.onAccountClick,
                searchFocusRequester = searchFocus,
                searchDownTarget = searchDownTarget,
                searchSlot = searchSlot,
            )
            content()
        }
    }
}
