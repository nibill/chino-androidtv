package cloud.nalet.chino.tv.ui.theme

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme

/*
 * The words under a card's poster, as each place draws them. The library's
 * card of a place and an addon's card there take them from here, both, so an
 * addon's card is the library's card of its place (the specification,
 * chino, 19.6; change 19.C20) and the two can't drift apart. A row's library
 * card has a third line of its own, the hint for its options, which an
 * addon's card, without options, has not.
 */

/** Where a card stands. */
enum class CardPlace {
    /** A row: home's shelves, an addon's page. */
    Row,

    /** Search's titles, and an addon's group beside them. */
    Search,

    /** A title's page: more like this, and an addon's section after it. */
    MoreLikeThis,
}

/** A card's words: the room around them, the gap between the title and the
 *  line, and their styles. */
@Immutable
data class CardWords(
    val padding: PaddingValues,
    val gap: Dp,
    val title: TextStyle,
    val line: TextStyle,
)

/** The words of a card in [place]. */
@Composable
@ReadOnlyComposable
fun cardWords(place: CardPlace): CardWords {
    val body = LocalTextStyle.current
    return when (place) {
        CardPlace.Row -> CardWords(
            padding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            gap = 0.dp,
            title = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            line = MaterialTheme.typography.bodySmall,
        )
        CardPlace.Search -> CardWords(PaddingValues(12.dp), 4.dp, body.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium), body.copy(fontSize = 14.sp))
        CardPlace.MoreLikeThis -> CardWords(PaddingValues(8.dp), 4.dp, body.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium), body.copy(fontSize = 12.sp))
    }
}
