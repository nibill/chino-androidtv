package cloud.nalet.chino.tv.data.addons

import org.junit.Assert.assertEquals
import org.junit.Test

/** The cards of one content are one size (19.6; change 19.C20): the cases of
 *  chino-web's lib/addonCards.test.ts. */
class AddonCardsTest {
    private val asked = Badge("asked for", Tone.Blue)
    private fun card(line: String, badge: Badge?) = Card(title = "Sintel", line = line, picture = "", badge = badge, open = null)
    private val plain = card("2010", null)
    private val badged = card("2013", asked)
    private val bare = card("", null)

    @Test
    fun `19_C20 where one card of a content has a badge, every card of it keeps a place for one`() {
        // A group's or a section's one line.
        assertEquals(CardPlaces(badge = true), cardPlaces(listOf(listOf(plain, badged, bare))))
        // A page: the badge is in another row than the card asked about.
        assertEquals(CardPlaces(badge = true), cardPlaces(listOf(listOf(plain, bare), emptyList(), listOf(plain, badged))))
    }

    @Test
    fun `19_C20 where no card has a badge, none keeps a place`() {
        assertEquals(CardPlaces(badge = false), cardPlaces(listOf(listOf(plain, bare), listOf(plain))))
        assertEquals(CardPlaces(badge = false), cardPlaces(emptyList()))
        assertEquals(CardPlaces(badge = false), cardPlaces(listOf(emptyList())))
        assertEquals(CardPlaces(badge = false), OWN_PLACES)
    }

    @Test
    fun `19_C20 a card shows its badge, keeps the place empty beside one that has one, and has no place otherwise`() {
        val kept = cardPlaces(listOf(listOf(plain, badged)))
        assertEquals(BadgePlace.Shown, cardFace(badged, kept).badge)
        assertEquals(BadgePlace.Kept, cardFace(plain, kept).badge)
        assertEquals(BadgePlace.Kept, cardFace(bare, kept).badge)
        assertEquals(BadgePlace.None, cardFace(plain, OWN_PLACES).badge)
        // Its own badge shows whatever the others have.
        assertEquals(BadgePlace.Shown, cardFace(badged, OWN_PLACES).badge)
    }

    @Test
    fun `19_C20 a card without a line keeps the line's place, empty`() {
        assertEquals("", cardFace(bare, OWN_PLACES).line)
        assertEquals("2010", cardFace(plain, OWN_PLACES).line)
    }
}
