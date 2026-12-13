package cloud.nalet.chino.tv.ui.frame

import cloud.nalet.chino.tv.ui.notices.NoticesBell

/** A frame's items leading nowhere a test looks at: the views and settings
 *  given, each doing nothing, [onWatchlist] and the bell where a test asks. */
internal fun quietNav(noticesBell: NoticesBell? = null, onWatchlist: () -> Unit = {}) = FrameNav(
    onHome = {}, onMovies = {}, onSeries = {}, onWatchlist = onWatchlist, onZap = {}, onSettings = {},
    noticesBell = noticesBell,
)
