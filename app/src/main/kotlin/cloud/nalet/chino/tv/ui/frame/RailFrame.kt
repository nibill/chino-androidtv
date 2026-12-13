package cloud.nalet.chino.tv.ui.frame

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.ui.theme.tvDp

/*
 * The rail's focus (docs/chino, the frame, 2.5; 2.C7): the rail is open
 * exactly while one of its items has the focus, and closed otherwise.
 *
 * - A fresh press of Left from the page's first column opens it, onto the
 *   current item, or home where none is current. Up and Down never enter it,
 *   nor does a held Left's repeat.
 * - In it, Up and Down move one row and stop at its ends; Left does nothing.
 *   OK acts on its first press only; its repeats and its release do nothing,
 *   on the rail or on the page.
 * - Right or Back closes it: the focus goes back to the page item that had
 *   it, or the screen's first focus where that item is gone. Back does
 *   nothing else. That key's repeats are dropped until it is let go. Where
 *   the page has nothing to take the focus yet, the rail stays open and
 *   Back is the screen's own, except where it would leave the app: there
 *   it does nothing. The app is never left from an open rail.
 * - An item that goes while it has the focus hands it to the next item
 *   below it, else the one above, and the rail stays open.
 * - While a layer over the screen - a dialog, a menu, a panel - has the
 *   focus, no arrow leaves it: the rail cannot be entered and no arrow
 *   comes onto the page under it. Back is the layer's - also for a layer
 *   that came up while the rail had the focus: Back puts the focus in it
 *   and is the layer's.
 */

/** Where the page starts: 28 dp right of the closed rail. */
internal val PageStart = tvDp(132f)

/** What the frame remembers between keys, read and written as the keys go,
 *  outside the composition. */
private class RailKeys {
    /** The rail's group has the focus, as last told. */
    var railFocused = false

    /** The item that had the focus last, while the rail has it. */
    var focusedItem: RailItem? = null

    /** Whether the Left being handled is a fresh press, not a repeat. */
    var freshLeft = false

    /** The rail was opened by Left from the page, whose item it left is
     *  kept to come back to. */
    var cameByLeft = false

    /** The key that closed the rail, its repeats and release dropped until
     *  it is let go. */
    var dropUntilUp: Key? = null

    /** An OK that went down on the rail: its repeats and release are the
     *  rail's, wherever the focus is now. */
    var okFromRail = false

    /** The items the rail showed last, top to bottom. */
    var shown: List<RailItem> = emptyList()

    /** The item to give the focus to, where the one that had it is gone. */
    var handOff: RailItem? = null
}

/** Whether a layer of the frame's overlay - a dialog, a menu, a panel - has
 *  the focus, as last told: while it has, the frame gives the focus nowhere
 *  else. */
internal class FrameLayer {
    var held = false
        internal set
}

/**
 * The frame with the new rail: the page beside it in [content], the rail
 * over the page's left edge, and the rail's focus. [current] is the
 * screen's item; the avatar is [account]'s; the bell shows [bell] where it
 * is not null, more is on the rail while [moreShown]. OK on an item tells
 * [onItem]: on the current item, the focus first goes to the screen's first
 * focus, [pageFirst], so the view starts over at its top.
 *
 * [railFocus] is on the item the rail opens onto: where a screen with
 * nothing to focus yet holds the focus, which opens the rail. [page] is on
 * the page: asked for the focus, its first item takes it. [overlay] lies
 * over the page and the rail: a dialog, the card's menu. [railEntry] is the
 * rail's way in for a page control whose Left is set to it: that Left opens
 * the rail as a fresh Left from the page's edge does, a held Left's repeat
 * not. [layer] tells whether a layer of the overlay has the focus;
 * [onLeftFromPage] hears each fresh Left on the page, before the focus
 * moves with it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun RailFrame(
    current: RailItem?,
    account: Account?,
    bell: RailBell?,
    moreShown: Boolean,
    onItem: (RailItem) -> Unit,
    modifier: Modifier = Modifier,
    railFocus: FocusRequester = remember { FocusRequester() },
    pageFirst: FocusRequester? = null,
    page: FocusRequester = remember { FocusRequester() },
    railEntry: FocusRequester = remember { FocusRequester() },
    layer: FrameLayer = remember { FrameLayer() },
    onLeftFromPage: () -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val keys = remember { RailKeys() }
    val requesters = remember { RailItem.entries.associateWith { FocusRequester() } }
    var open by remember { mutableStateOf(false) }
    val layerFocus = remember { FocusRequester() }
    // What Back does on this screen: something in the app takes it, or it
    // leaves the app.
    val back = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    val shown = listOfNotNull(
        RailItem.Avatar, RailItem.Search, RailItem.Home, RailItem.Movies, RailItem.Shows, RailItem.Watchlist, RailItem.Zap,
        RailItem.More.takeIf { moreShown },
        RailItem.Notifications.takeIf { bell != null },
        RailItem.Settings,
    )
    // Where the rail opens: the current item, else home.
    val landing = current?.takeIf { it in shown } ?: RailItem.Home

    // The item with the focus is going: the next one below it takes it,
    // else the one above.
    val going = keys.focusedItem
    if (keys.railFocused && going != null && going !in shown) {
        val was = keys.shown.indexOf(going)
        keys.handOff = keys.shown.drop(was + 1).firstOrNull { it in shown }
            ?: keys.shown.take(maxOf(was, 0)).lastOrNull { it in shown }
    }
    SideEffect {
        keys.shown = shown
        keys.handOff?.let {
            keys.handOff = null
            requesters.getValue(it).requestFocus()
        }
    }

    // Back on the page: the item that had the focus, else the screen's first
    // focus, else the page's first item. Where the page has nothing to take
    // it, the focus stays where it is.
    fun close(toFirst: Boolean = false) {
        if (!toFirst && keys.cameByLeft && page.restoreFocusedChild()) return
        pageFirst?.let { runCatching { it.requestFocus() } }
        if (keys.railFocused) runCatching { page.requestFocus() }
    }

    fun ok(item: RailItem) {
        if (item == current) close(toFirst = true)
        onItem(item)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e -> keys.guard(e) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = PageStart)
                .focusRequester(page)
                .focusGroup()
                .onPreviewKeyEvent { e ->
                    // The page item a fresh Left leaves from, for Right and
                    // Back to come back to.
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionLeft && e.nativeKeyEvent.repeatCount == 0) {
                        page.saveFocusedChild()
                        onLeftFromPage()
                    }
                    false
                },
            content = content,
        )
        TvRail(
            current = current,
            open = open,
            account = account,
            bell = bell,
            moreShown = moreShown,
            onItem = ::ok,
            modifier = Modifier
                .onFocusChanged {
                    keys.railFocused = it.hasFocus
                    if (!it.hasFocus) {
                        keys.focusedItem = null
                        keys.cameByLeft = false
                    }
                    open = it.hasFocus
                }
                .focusRequester(railEntry)
                .focusProperties {
                    // Of the arrows only a fresh Left comes in, onto the
                    // current item. A screen that holds the focus on an item
                    // (Enter) puts it there.
                    enter = { dir ->
                        when {
                            // Under a layer with the focus, the rail is out
                            // of reach.
                            layer.held -> FocusRequester.Cancel
                            dir == FocusDirection.Left && keys.freshLeft -> {
                                keys.cameByLeft = true
                                requesters.getValue(landing)
                            }
                            dir == FocusDirection.Enter -> FocusRequester.Default
                            else -> FocusRequester.Cancel
                        }
                    }
                    // No arrow leaves it by the nearest item: Right and Back
                    // close it. A focus the frame or a screen asks for
                    // elsewhere goes there (Compose asks with Enter or Exit).
                    exit = { dir ->
                        if (dir == FocusDirection.Enter || dir == FocusDirection.Exit) FocusRequester.Default else FocusRequester.Cancel
                    }
                }
                .focusGroup()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    // Up and Down are Compose's own: it looks in the rail
                    // first, and no arrow leaves it (exit).
                    when (e.key) {
                        Key.DirectionRight -> {
                            keys.dropUntilUp = e.key
                            close()
                            true
                        }
                        // Back closes the rail and does nothing else. Where
                        // the page has nothing to take the focus yet, the
                        // rail can't close: Back is the screen's then -
                        // unless it would leave the app (nothing in the app
                        // takes it), where it does nothing. Where a layer
                        // came up while the rail had the focus, Back is the
                        // layer's: the focus goes into the layer before
                        // close() could move it to the page under it.
                        Key.Back -> {
                            runCatching { layerFocus.requestFocus() }
                            if (!layer.held) close()
                            if ((layer.held || keys.railFocused) && back?.hasEnabledCallbacks() == true) {
                                false
                            } else {
                                keys.dropUntilUp = e.key
                                true
                            }
                        }
                        else -> false
                    }
                },
            item = { item ->
                Modifier
                    .focusRequester(requesters.getValue(item))
                    .then(if (item == landing) Modifier.focusRequester(railFocus) else Modifier)
                    .onFocusChanged { if (it.isFocused) keys.focusedItem = item }
            },
        )
        // The layers: while one has the focus no arrow leaves it - into the
        // rail or onto the page under it. A focus the screen asks for on the
        // page - the opener, as the layer goes - goes there (Compose asks
        // with Enter or Exit); the rail takes none (its enter).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onFocusChanged { layer.held = it.hasFocus }
                .focusRequester(layerFocus)
                .focusProperties {
                    exit = { dir ->
                        if (dir == FocusDirection.Enter || dir == FocusDirection.Exit) FocusRequester.Default else FocusRequester.Cancel
                    }
                }
                .focusGroup(),
            content = overlay,
        )
    }
}

/** The frame's look at every key before the page or the rail has it: true
 *  where it is taken here. */
private fun RailKeys.guard(e: KeyEvent): Boolean {
    val code = e.nativeKeyEvent.keyCode
    val down = e.type == KeyEventType.KeyDown
    // The key that closed the rail: its repeats and release do nothing.
    dropUntilUp?.let { closing ->
        if (e.key == closing) {
            if (!down) dropUntilUp = null
            return true
        }
    }
    if (down && e.key == Key.DirectionLeft) freshLeft = e.nativeKeyEvent.repeatCount == 0
    if (code in RailOkKeys) {
        if (down && e.nativeKeyEvent.repeatCount == 0) {
            okFromRail = railFocused
            return false
        }
        if (okFromRail) {
            if (!down) okFromRail = false
            return true
        }
    }
    return false
}
