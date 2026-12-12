package cloud.nalet.chino.tv.ui.addons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import cloud.nalet.chino.tv.data.addons.COULDNT_LOAD_PAGE
import cloud.nalet.chino.tv.data.addons.NOTHING_HERE_YET
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Issue 48: an addon's page draws its parts at the sizes of chapter 19's TV
 * figures, on a screen of 1920 × 1080 - a list's row picture 80 × 120
 * (figure 19.13), the poster of a page for one thing 240 × 360 (figure
 * 19.16), and the picture of "nothing here yet" and "couldn't load this page"
 * 320 × 240 under a heading of 32 px (figure 19.23) - as the Samsung TV app
 * draws them. Each is measured as drawn, in the screen's pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class AddonFigureSizesTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var screen: View

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            screen = LocalView.current
            val context = LocalContext.current
            val pictures = remember(context) { paintedPictures(context) }
            CompositionLocalProvider(LocalAddonPictures provides pictures) {
                ChinoTvTheme { content() }
            }
        }
        compose.waitForIdle()
    }

    /** The width and the height, in pixels, of what is drawn in the sample
     *  picture's one colour. */
    private fun pictureDrawn(): Pair<Int, Int> {
        val shot = compose.runOnIdle {
            Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888).also { screen.draw(Canvas(it)) }
        }
        val magenta = 0xFFFF00FF.toInt()
        var left = Int.MAX_VALUE
        var top = Int.MAX_VALUE
        var right = -1
        var bottom = -1
        for (y in 0 until shot.height) for (x in 0 until shot.width) {
            if (shot.getPixel(x, y) == magenta) {
                left = minOf(left, x); top = minOf(top, y)
                right = maxOf(right, x); bottom = maxOf(bottom, y)
            }
        }
        check(right >= 0) { "the picture is drawn nowhere" }
        return (right - left + 1) to (bottom - top + 1)
    }

    /** The size, in pixels, of the text [words] is set in. */
    private fun textPx(words: String): Float {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(words).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val input = layouts.single().layoutInput
        return with(input.density) { input.style.fontSize.toPx() }
    }

    @Test
    fun `issue 48 a list's row picture is 80 by 120`() {
        show { ListTemplate(listOf(ITEMS[1].copy(picture = picture("magenta"))), ORIGIN, onOpen = null, onHold = null, now = NOW) }
        assertEquals(80 to 120, pictureDrawn())
    }

    @Test
    fun `issue 48 the poster of a page for one thing is 240 by 360`() {
        show {
            DetailTemplate(
                "requests",
                WING_IT.copy(picture = picture("magenta"), sections = emptyList()),
                ORIGIN,
                onOpen = null,
                onAction = null,
                now = NOW,
            )
        }
        assertEquals(240 to 360, pictureDrawn())
    }

    @Test
    fun `issue 48 nothing here yet has its picture at 320 by 240 under a heading of 32 px`() {
        show { AddonEmpty("") }
        val picture = compose.onNodeWithTag(STATE_PICTURE_TAG).fetchSemanticsNode().size
        assertEquals(320 to 240, picture.width to picture.height)
        assertEquals(32f, textPx(NOTHING_HERE_YET), 0.01f)
    }

    @Test
    fun `issue 48 couldn't load this page has its picture at 320 by 240 under a heading of 32 px`() {
        show { AddonFailed(status = null, addonTitle = "requests", onRetry = {}, focusFirst = false) }
        val picture = compose.onNodeWithTag(STATE_PICTURE_TAG).fetchSemanticsNode().size
        assertEquals(320 to 240, picture.width to picture.height)
        assertEquals(32f, textPx(COULDNT_LOAD_PAGE), 0.01f)
    }
}
