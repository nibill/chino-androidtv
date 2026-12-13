package cloud.nalet.chino.tv.ui.player

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource

/*
 * What the player screen does with a player error and how it starts a
 * player, apart from the screen so the tests reach it: the screen hands the
 * error to the view model (PlayerViewModel.onPlayerError), which reads it
 * here, asks the recovery, and carries out the steps given here.
 */

/** What a player error says, as the recovery and the error page need it. */
data class PlayerErrorReading(
    /** The status the server answered the failed request with; null where
     *  none came. */
    val httpStatus: Int?,
    /** The link that failed, for the playback report. */
    val failedUrl: String?,
    /** A 404 on a master: the title has nothing to stream. */
    val manifestMissing: Boolean,
    /** The player was to play (playWhenReady) when it failed: a rebuild
     *  goes on playing, else it is built paused. */
    val playing: Boolean,
)

fun readPlayerError(error: PlaybackException, playWhenReady: Boolean): PlayerErrorReading {
    val http = error.cause as? HttpDataSource.InvalidResponseCodeException
    val url = http?.dataSpec?.uri?.toString()
    return PlayerErrorReading(
        httpStatus = http?.responseCode,
        failedUrl = url,
        manifestMissing = http?.responseCode == 404 && url?.contains(".m3u8") == true,
        playing = playWhenReady,
    )
}

/** The play ends with an error page: what [PlayerViewModel.reportPlaybackError] is told. */
data class PlaybackStop(
    val code: String,
    val message: String?,
    val type: String?,
    val httpStatus: Int?,
    val failedUrl: String?,
)

/** What is done once [recovery] has answered an error. */
data class PlayerErrorSteps(
    /** The automatic bug report is filed: for every error but a token that
     *  was signed anew, which is no fault. */
    val fileReport: Boolean,
    /** The screen prepares the same player again where it stands. */
    val prepareInPlace: Boolean,
    /** The play ends: what the error page is told; null while it goes on. */
    val stop: PlaybackStop?,
)

fun playerErrorSteps(error: PlaybackException, reading: PlayerErrorReading, recovery: Recovery): PlayerErrorSteps =
    PlayerErrorSteps(
        fileReport = recovery != Recovery.SignAnew,
        prepareInPlace = recovery == Recovery.RetryInPlace,
        stop = if (recovery == Recovery.GiveUp || recovery == Recovery.Wait) {
            PlaybackStop(
                code = error.errorCodeName,
                message = error.message,
                type = error.cause?.javaClass?.simpleName,
                httpStatus = reading.httpStatus,
                failedUrl = reading.failedUrl,
            )
        } else {
            null
        },
    )

/**
 * Starts [player] on [mediaItem] as [ready] says: at its resume position,
 * playing, or paused where it is a rebuild of a paused play
 * ([PlayerUiState.Ready.startPaused]).
 */
fun startPlayer(player: Player, mediaItem: androidx.media3.common.MediaItem, ready: PlayerUiState.Ready) {
    player.setMediaItem(mediaItem)
    player.prepare()
    if (ready.resumePositionSec > 0) player.seekTo(ready.resumePositionSec * 1000L)
    // Paused where the player it replaces was paused: a rebuild for a token
    // signed anew goes on when the viewer presses play.
    player.playWhenReady = !ready.startPaused
}
