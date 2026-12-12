package cloud.nalet.chino.tv.ui.addons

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
 * ends on one edge, with its title and its line level with the others'. The
 * titles are invented.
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
}
