package cloud.nalet.chino.tv.ui.addons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cloud.nalet.chino.tv.data.model.Item
import cloud.nalet.chino.tv.ui.detail.SimilarCard
import cloud.nalet.chino.tv.ui.search.SearchCard
import cloud.nalet.chino.tv.ui.theme.CardPlace
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import cloud.nalet.chino.tv.data.addons.Badge
import cloud.nalet.chino.tv.data.addons.Card
import cloud.nalet.chino.tv.data.addons.CardRow
import cloud.nalet.chino.tv.data.addons.Tone
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An addon's cards as drawn on a TV are one size (the specification, chino,
 * 19.6; change 19.C20): every card of a line, and of a page's rows together,
 * ends on one edge, with its title and its line level with the others'; and
 * a card without a badge is the library's card of its place, as high and its
 * words on the same lines: search's titles for a group in search, more like
 * this for a section on a title's page. The titles are invented.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h2000dp-xhdpi")
class AddonCardsScreenTest {
    @get:Rule val compose = createComposeRule()

    private val asked = Badge("asked for", Tone.Blue)
    private fun card(title: String, line: String, badge: Badge? = null) = Card(title = title, line = line, picture = "", badge = badge, open = null)

    private fun show(content: @Composable () -> Unit) = compose.setContent { ChinoTvTheme { content() } }

    /** Each card's bounds, by its title. */
    private fun bounds(vararg titles: String): Map<String, Rect> = titles.associateWith { t ->
        compose.onNode(hasContentDescription(t, substring = true)).fetchSemanticsNode().boundsInRoot
    }

    private fun titleTop(title: String) =
        compose.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun `19_C20 a line of cards with and without a line and a badge ends on one edge`() {
        val cards = listOf(card("Lanterns", "2010", asked), card("Harbour", "2011"), card("Quiet Hills", ""))
        show { AddonCardLine(cards, origin = null, onOpen = null) }
        val at = bounds("Lanterns", "Harbour", "Quiet Hills")
        assertEquals("the cards' heights ${at.mapValues { it.value.height }}", 1, at.values.map { it.height }.distinct().size)
        assertEquals("one edge", 1, at.values.map { it.bottom }.distinct().size)
        assertEquals("the titles level", 1, listOf("Lanterns", "Harbour", "Quiet Hills").map(::titleTop).distinct().size)
    }

    @Test
    fun `19_C20 a page's cards keep a badge's place where its only badge is in another row`() {
        val rows = listOf(
            CardRow("new open films", listOf(card("Harbour", "2011"), card("Quiet Hills", ""))),
            CardRow("asked for", listOf(card("Lanterns", "2010", asked))),
        )
        show { RowsTemplate(rows, origin = null, onOpen = null) }
        val at = bounds("Harbour", "Quiet Hills", "Lanterns")
        assertEquals("the cards' heights ${at.mapValues { it.value.height }}", 1, at.values.map { it.height }.distinct().size)
    }

    private val film = Item(id = "m1", title = "Lighthouse", kind = "movie", year = 2012)

    private fun text(words: String) = compose.onNode(hasText(words), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /**
     * [library], the library's card of a place, and a line of the addon's
     * cards without a badge in [place], [width] wide, one under the other:
     * the addon's exactly as high as the library's, their titles and lines
     * on the same lines.
     */
    private fun theLibrarysCardOf(place: CardPlace, width: Dp, library: @Composable () -> Unit) {
        val cards = listOf(card("Harbour", "2011"), card("Quiet Hills", "2009"))
        show {
            Column {
                Row(Modifier.testTag("library")) { library() }
                AddonCardLine(cards, origin = null, onOpen = null, cardWidth = width, place = place)
            }
        }
        val lib = compose.onNodeWithTag("library").fetchSemanticsNode().boundsInRoot
        val libTitle = text("Lighthouse")
        val libLine = text("2012")
        for ((title, line) in listOf("Harbour" to "2011", "Quiet Hills" to "2009")) {
            val card = bounds(title).getValue(title)
            assertEquals("$title as high as the library's", lib.height, card.height, 0.5f)
            val t = text(title)
            val l = text(line)
            assertEquals("$title's title on the library's title's line", libTitle.top - lib.top, t.top - card.top, 0.5f)
            assertEquals("$title's title as high as the library's", libTitle.height, t.height, 0.5f)
            assertEquals("$title's line on the library's line", libLine.top - lib.top, l.top - card.top, 0.5f)
            assertEquals("$title's line as high as the library's", libLine.height, l.height, 0.5f)
        }
    }

    @Test
    fun `19_C20 in search a group's card is the library's card of search`() {
        val width = searchPosterWidth(960.dp - 96.dp)
        theLibrarysCardOf(CardPlace.Search, width) { Column(Modifier.width(width)) { SearchCard(item = film, posterUrl = "", onClick = {}) } }
    }

    @Test
    fun `19_C20 on a title's page a section's card is the card of more like this`() =
        theLibrarysCardOf(CardPlace.MoreLikeThis, 180.dp) { SimilarCard(item = film, posterUrl = "", saved = false, onClick = {}) }
}
