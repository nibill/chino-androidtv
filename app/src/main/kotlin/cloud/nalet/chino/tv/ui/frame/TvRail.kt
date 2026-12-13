package cloud.nalet.chino.tv.ui.frame

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import cloud.nalet.chino.tv.R
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.badgeText
import cloud.nalet.chino.tv.ui.auth.Avatar
import cloud.nalet.chino.tv.ui.theme.ChinoAccent
import cloud.nalet.chino.tv.ui.theme.ChinoFocus
import cloud.nalet.chino.tv.ui.theme.ChinoBg
import cloud.nalet.chino.tv.ui.theme.ChinoBorder
import cloud.nalet.chino.tv.ui.theme.ChinoFg
import cloud.nalet.chino.tv.ui.theme.ChinoInterFamily
import cloud.nalet.chino.tv.ui.theme.ChinoMonoFamily
import cloud.nalet.chino.tv.ui.theme.ChinoMuted
import cloud.nalet.chino.tv.ui.theme.ChinoPanel
import cloud.nalet.chino.tv.ui.theme.FocusKind
import cloud.nalet.chino.tv.ui.theme.ItemFocus
import cloud.nalet.chino.tv.ui.theme.focusStyle
import cloud.nalet.chino.tv.ui.theme.rememberItemFocus
import cloud.nalet.chino.tv.ui.theme.tvDp
import cloud.nalet.chino.tv.ui.theme.tvSp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Tv
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Zap

/*
 * The TV's rail (docs/chino, the frame, 2.5, figures 2.11 and 2.12; 2.C7):
 * the frame's one part on a TV, with no top bar. From its top: the avatar,
 * search, home, movies, shows, watchlist and zap; at its foot more (while
 * the server offers an addon's page, 19.5.5), notifications (while the
 * server's notices answer, 15.8, 15.C7) and settings.
 *
 * Closed it is a column of icons, the current item marked by a blue bar on
 * its left; open, each icon has its name beside it, the avatar the
 * account's name, and the focused row the design system's TV focus for a
 * row. The panel grows from 104 to 248 dp - wider, to 320 dp at the most,
 * where a name is longer - over the page, which stays where it is.
 *
 * Lengths are the TV's own dp (1/960 of the screen's width, [tvDp]).
 */

/** The closed panel's width, from the screen's left edge. */
val RailClosedWidth: Dp = tvDp(104f)

/** The open panel's width as figure 2.12 draws it, and the most it grows
 *  to where a name is longer. */
val RailOpenWidth: Dp = tvDp(248f)
val RailOpenMaxWidth: Dp = tvDp(320f)

/** Where the items' column starts: the safe area's left edge. */
private val ColumnStart = tvDp(48f)

/** The column's top and foot: a grown first or last row's ring stays inside
 *  the safe area's 27 dp. */
private val ColumnTop = tvDp(28f)
private val ColumnBottom = tvDp(28f)

/** Right of an open row, to the panel's edge. */
private val RowEnd = tvDp(16f)

private val Cell = tvDp(40f)
private val Icon = tvDp(20f)
private val IconStart = tvDp(10f)
private val LabelGap = tvDp(14f)
private val LabelEnd = tvDp(14f)
private val Between = tvDp(6f)
private val AfterAvatar = tvDp(12f)
private val AvatarSize = tvDp(32f)
private val NameGap = tvDp(12f)

private val LabelSize = tvSp(14f)
private val BadgeSize = tvSp(10f)

/** The open rail opens and closes in the design system's TV focus time,
 *  easing out as its focus does. */
private const val OPEN_MILLIS = 150

/** The open rail's width for names of which the longest is [longestLabel]
 *  wide: as wide as that name needs, between 248 and 320 dp. */
internal fun openRailWidth(longestLabel: Dp): Dp {
    val needed = ColumnStart + IconStart + Icon + LabelGap + longestLabel + LabelEnd + RowEnd
    return min(max(RailOpenWidth, needed), RailOpenMaxWidth)
}

/** What the rail's bell shows: the person's unread notices. */
class RailBell(val unread: Int)

/**
 * The rail: [current] the item of the screen - none for a screen that is no
 * item's - [open] or closed. The avatar is [account]'s; the bell shows
 * [bell]'s count, and is left out where it is null; more is on the rail
 * where [moreShown]. OK on an item tells [onItem]. [item] gives each item
 * the modifiers the frame puts on it (its requester, its keys), before its
 * focus target.
 */
@Composable
fun TvRail(
    current: RailItem?,
    open: Boolean,
    account: Account?,
    bell: RailBell?,
    moreShown: Boolean,
    onItem: (RailItem) -> Unit,
    modifier: Modifier = Modifier,
    item: (RailItem) -> Modifier = { Modifier },
) {
    val labels = RailItem.entries.associateWith { railLabel(it) }
    // As wide as the longest name needs, between 248 and 320 dp.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = TextStyle(fontFamily = ChinoMonoFamily, fontWeight = FontWeight.Medium, fontSize = LabelSize)
    val longest = remember(labels, density) {
        with(density) {
            labels.filterKeys { it != RailItem.Avatar }.values.maxOf { measurer.measure(it, labelStyle).size.width.toDp() }
        }
    }
    val openWidth = openRailWidth(longest)
    val width by animateDpAsState(
        targetValue = if (open) openWidth else RailClosedWidth,
        animationSpec = tween(OPEN_MILLIS, easing = ChinoFocus.SettleEasing),
        label = "rail",
    )
    val rowWidth = width - ColumnStart - RowEnd
    val railName = stringResource(R.string.frame_tv_rail)
    Box(
        modifier = modifier
            .width(width)
            .fillMaxHeight()
            .background(if (open) ChinoPanel else ChinoBg.copy(alpha = 0.9f))
            .drawBehind {
                if (open) {
                    val x = size.width - 0.5f * tvDp(1f).toPx()
                    drawLine(ChinoBorder, Offset(x, 0f), Offset(x, size.height), strokeWidth = tvDp(1f).toPx())
                }
            }
            .clipToBounds()
            .semantics { paneTitle = railName },
    ) {
        Column(modifier = Modifier.padding(start = ColumnStart, top = ColumnTop, bottom = ColumnBottom).fillMaxHeight()) {
            AvatarRow(
                account = account,
                width = rowWidth,
                open = open,
                onClick = { onItem(RailItem.Avatar) },
                modifier = item(RailItem.Avatar),
            )
            Spacer(Modifier.height(AfterAvatar))
            val top = listOf(RailItem.Search, RailItem.Home, RailItem.Movies, RailItem.Shows, RailItem.Watchlist, RailItem.Zap)
            // Each row keyed by its item: an item that goes takes its own
            // row, and its focus, with it.
            top.forEachIndexed { i, it ->
                key(it) {
                    if (i > 0) Spacer(Modifier.height(Between))
                    RailRow(it, labels.getValue(it), it == current, rowWidth, onClick = { onItem(it) }, modifier = item(it))
                }
            }
            Spacer(Modifier.weight(1f))
            val foot = listOfNotNull(
                RailItem.More.takeIf { moreShown },
                RailItem.Notifications.takeIf { bell != null },
                RailItem.Settings,
            )
            foot.forEachIndexed { i, it ->
                key(it) {
                if (i > 0) Spacer(Modifier.height(Between))
                RailRow(
                    it,
                    labels.getValue(it),
                    it == current,
                    rowWidth,
                    onClick = { onItem(it) },
                    modifier = item(it),
                    unread = if (it == RailItem.Notifications) bell?.unread ?: 0 else 0,
                )
                }
            }
        }
    }
}

/** An item's name, as the open rail writes it and a screen reader hears it
 *  (2.8): the avatar's is the account's own. */
@Composable
internal fun railLabel(item: RailItem): String = when (item) {
    RailItem.Avatar -> ""
    RailItem.Search -> stringResource(R.string.frame_tv_rail_search)
    RailItem.Home -> stringResource(R.string.frame_tv_rail_home)
    RailItem.Movies -> stringResource(R.string.frame_tv_rail_movies)
    RailItem.Shows -> stringResource(R.string.frame_tv_rail_shows)
    RailItem.Watchlist -> stringResource(R.string.frame_tv_rail_watchlist)
    RailItem.Zap -> stringResource(R.string.frame_tv_rail_zap)
    RailItem.More -> stringResource(R.string.frame_tv_rail_more)
    RailItem.Notifications -> stringResource(R.string.frame_tv_rail_notifications)
    RailItem.Settings -> stringResource(R.string.frame_tv_rail_settings)
}

private fun railIcon(item: RailItem): ImageVector = when (item) {
    RailItem.Search -> Lucide.Search
    RailItem.Home -> Lucide.House
    RailItem.Movies -> Lucide.Film
    RailItem.Shows -> Lucide.Tv
    RailItem.Watchlist -> Lucide.Bookmark
    RailItem.Zap -> Lucide.Zap
    RailItem.More -> Lucide.Ellipsis
    RailItem.Notifications -> Lucide.Bell
    RailItem.Settings -> Lucide.Settings
    RailItem.Avatar -> error("the avatar has no icon")
}

/** OK on a rail item: on the key's first press only. A held OK's repeats
 *  are taken and do nothing, so the item acts once however long it is
 *  held. */
private fun Modifier.okOpens(onClick: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.keyCode in RailOkKeys) {
        if (e.nativeKeyEvent.repeatCount == 0) onClick()
        true
    } else {
        false
    }
}

/** The keys that are OK on the rail: the remote's, and a keyboard's Enter. */
internal val RailOkKeys = setOf(android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER)

/** A row of the rail: the 40-dp cell with the icon, the name beside it
 *  where the rail is open; the current one with the blue bar, the focused
 *  one in the TV focus for a row, which takes the bar's place. */
@Composable
private fun RailRow(
    item: RailItem,
    label: String,
    current: Boolean,
    width: Dp,
    onClick: () -> Unit,
    modifier: Modifier,
    unread: Int = 0,
    focus: ItemFocus = rememberItemFocus(),
) {
    val lit = current || focus.focused
    val currentWord = stringResource(R.string.frame_tv_rail_current)
    val said = if (item == RailItem.Notifications && unread > 0) pluralStringResource(R.plurals.frame_tv_bell_unread, unread, unread) else label
    Row(
        modifier = modifier
            .width(width)
            .height(Cell)
            .focusStyle(focus, FocusKind.Row, surface = Color.Transparent, cameFrom = current && !focus.focused, origin = TransformOrigin(0f, 0.5f))
            .focusable()
            .okOpens(onClick)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = said
                role = Role.Button
                if (current) stateDescription = currentWord
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(Cell)) {
            Icon(
                imageVector = railIcon(item),
                contentDescription = null,
                tint = if (lit) ChinoFg else ChinoMuted,
                modifier = Modifier.padding(start = IconStart).size(Icon).align(Alignment.CenterStart),
            )
            if (unread > 0) Badge(unread, Modifier.align(Alignment.TopEnd).offset(x = -tvDp(2f), y = tvDp(4f)))
        }
        Text(
            text = label,
            color = if (lit) ChinoFg else ChinoMuted,
            fontFamily = ChinoMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = LabelSize,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(start = LabelGap - (Cell - IconStart - Icon), end = LabelEnd),
        )
    }
}

/** The bell's count: "2", "99+" past 99; none at 0. Heard in the bell's
 *  name, not of itself. */
@Composable
private fun Badge(unread: Int, modifier: Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = tvDp(16f))
            .widthIn(min = tvDp(16f))
            .background(ChinoAccent)
            .padding(horizontal = tvDp(3f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = badgeText(unread),
            color = ChinoBg,
            fontFamily = ChinoMonoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = BadgeSize,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The avatar's row: the 32-dp square centred in the 40-dp cell, the
 *  account's name 12 dp after it where the rail is open - on two lines
 *  rather than cut. A screen reader hears the account's name (2.C9). With
 *  no account it is a person's icon, as an item's, named "Account". */
@Composable
private fun AvatarRow(
    account: Account?,
    width: Dp,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    focus: ItemFocus = rememberItemFocus(),
) {
    val name = account?.displayName ?: stringResource(R.string.frame_tv_rail_account)
    Row(
        modifier = modifier
            .width(width)
            .heightIn(min = Cell)
            .focusStyle(focus, FocusKind.Row, surface = Color.Transparent, origin = TransformOrigin(0f, 0.5f))
            .focusable()
            .okOpens(onClick)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = name
                role = Role.Button
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(Cell), contentAlignment = Alignment.Center) {
            if (account != null) {
                Avatar(displayName = name, email = account.email, size = AvatarSize)
            } else {
                Icon(imageVector = Lucide.User, contentDescription = null, tint = if (focus.focused) ChinoFg else ChinoMuted, modifier = Modifier.size(Icon))
            }
        }
        if (open && account != null) {
            Text(
                text = name,
                color = ChinoFg,
                fontFamily = ChinoInterFamily,
                fontWeight = FontWeight.Medium,
                fontSize = LabelSize,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = NameGap - (Cell - AvatarSize) / 2, end = LabelEnd),
            )
        }
    }
}
