package cloud.nalet.chino.tv.ui.auth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import cloud.nalet.chino.tv.data.auth.Account
import cloud.nalet.chino.tv.data.auth.AccountStore
import cloud.nalet.chino.tv.ui.frame.RailItem
import cloud.nalet.chino.tv.ui.frame.TvRail
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import cloud.nalet.chino.tv.ui.theme.ChinoBg
import cloud.nalet.chino.tv.ui.theme.ChinoFocus
import cloud.nalet.chino.tv.ui.theme.ChinoTvTheme
import coil.Coil
import coil.ImageLoader
import coil.request.ErrorResult
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An account's avatar (the specification, chino, section 3.5.4): a square
 * with lowercase initials on the account's colour, the same as in chino's
 * other apps (3.C12), and no picture, so nobody is asked for one (3.C13).
 * Its golden image is in src/test/screenshots, beside FocusScreenshotTest's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class AvatarTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** What a picture was asked for, anywhere in the app. */
    private val asked = CopyOnWriteArrayList<Any>()

    @Before
    fun noPictures() {
        val loader = ImageLoader.Builder(ApplicationProvider.getApplicationContext<Context>())
            .components {
                add(coil.intercept.Interceptor { chain ->
                    asked += chain.request.data
                    ErrorResult(null, chain.request, IOException("no pictures in this test"))
                })
            }
            .build()
        Coil.setImageLoader(loader)
    }

    @After
    fun itsOwnLoaderAgain() = Coil.reset()

    private class Shared(val name: String, val email: String, val initials: String, val colour: String)

    private fun row(name: String, email: String, initials: String, colour: String) = Shared(name, email, initials, colour)

    // The same table, line for line, is in the tests of chino's four apps,
    // worked out apart from their code: a name, an email address, the
    // initials, the colour. All twelve colours are in it.
    private val shared = listOf(
        row("Demo User", "", "du", "58A6FF"), // a name alone, as it is written
        row("Demo", "viewer@example.com", "d", "EAB308"), // the email before the name
        row("Someone", "someone@example.org", "s", "4ADE80"),
        row("", "", "?", "58A6FF"), // neither
        row("Alex Urban", "alex.urban@example.com", "au", "9E86FF"),
        row("Alex Urban", "  Alex.Urban@Example.COM ", "au", "9E86FF"), // the same account, its email in another case
        row("Anna", "", "a", "FF6B6B"), // one word
        row("  Anna ", "   ", "a", "FF6B6B"), // the same: blanks around the name, a blank email
        row("Anna", "anna@example.com", "a", "14B8A6"),
        row("Ada Maria Lind", "ada@example.org", "am", "E879F9"), // three words
        row("demo.user", "demo.user@example.com", "du", "FB923C"), // a user name with a dot
        row("first_last-name", "", "fl", "EAB308"), // an underscore, a hyphen
        row("Mia\u00A0Lou", "", "ml", "9E86FF"), // a no-break space is a space
        row("Iris Ivy", "iris@example.com", "ii", "38BDF8"), // i, in a Turkish locale too
        row("\u00C9lodie \u00C5ngstr\u00F6m", "elodie@example.com", "\u00E9\u00E5", "F472B6"), // letters with an accent
        row("\uD83E\uDD8A Fox", "fox@example.org", "\uD83E\uDD8Af", "FB923C"), // a first character of two UTF-16 units
        row("\uD801\uDC14\uD801\uDC2F\uD801\uDC45", "", "\uD801\uDC3C", "FFB454"), // a capital of two UTF-16 units
        row("Long Address", "a.long.address.for.one.account@example.com", "la", "2EA043"), // far past 32 bits
    )

    @Test
    fun `3_C12 the initials and the colour are the ones every app gives an account`() {
        shared.forEach {
            assertEquals("the initials of '${it.name}'", it.initials, avatarInitials(it.name))
            assertEquals(
                "the colour of '${it.name}' '${it.email}'",
                Color(("FF" + it.colour).toLong(16)),
                avatarColor(avatarSeed(it.name, it.email)),
            )
        }
        assertEquals(12, shared.map { it.colour }.distinct().size)
    }

    @Test
    fun `3_C12 on a TV in Turkish the same`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("tr"))
        try {
            assertEquals("ii", avatarInitials("Iris Ivy"))
            assertEquals("iris@example.com", avatarSeed("", "IRIS@EXAMPLE.COM"))
        } finally {
            Locale.setDefault(before)
        }
    }

    private fun account(name: String, email: String) = Account(
        id = name, displayName = name, email = email, accessToken = "access", refreshToken = null,
        expiresAtEpochMillis = Long.MAX_VALUE, lastUsedAt = 0,
    )

    private val alex = account("Alex Urban", "alex.urban@example.com")
    private val anna = account("Anna", "anna@example.com")

    private var fontScale by mutableFloatStateOf(1f)

    @OptIn(ExperimentalComposeUiApi::class)
    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            val inputMode = LocalInputModeManager.current
            LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                ChinoTvTheme { content() }
            }
        }
        compose.waitForIdle()
    }

    /** The window as drawn. */
    private fun window(): Bitmap {
        val view = compose.activity.window.decorView
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(Canvas(shot)) }
        return shot
    }

    private fun avatarOf(name: String) =
        compose.onAllNodes(hasContentDescription("Avatar for $name"), useUnmergedTree = true)

    /** [name]'s one avatar, its four corners in [colour]. */
    private fun assertSquare(name: String, colour: Color): Rect {
        val px = avatarOf(name).assertCountEquals(1).fetchSemanticsNodes().single().boundsInWindow
        assertEquals("$name's avatar is as wide as high", px.width, px.height, 0.5f)
        val drawn = window()
        for (x in listOf(px.left.toInt() + 1, px.right.toInt() - 2)) {
            for (y in listOf(px.top.toInt() + 1, px.bottom.toInt() - 2)) {
                assertEquals("$name's avatar $px in its corner $x, $y", colour.toArgb(), drawn.getPixel(x, y))
            }
        }
        return px
    }

    @Test
    fun `3_C12 who's watching draws the accounts as squares, and the question before one leaves the TV too`() {
        val store = AccountStore(
            ApplicationProvider.getApplicationContext<Context>()
                .getSharedPreferences("avatar-test", Context.MODE_PRIVATE).also { it.edit().clear().commit() },
        )
        runBlocking { store.addOrUpdate(anna); store.addOrUpdate(alex) }
        show { AccountPickerScreen(store, onPicked = {}, onAddAccount = {}, forgetAccount = {}, onNoneLeft = {}) }
        assertSquare("Anna", Color(0xFF14B8A6))
        assertSquare("Alex Urban", Color(0xFF9E86FF))

        compose.onNode(hasText("Anna") and hasClickAction()).performSemanticsAction(SemanticsActions.OnLongClick)
        compose.waitForIdle()
        // The tile's, dimmed behind the question, and the question's own.
        val own = avatarOf("Anna").assertCountEquals(2).fetchSemanticsNodes().last().boundsInWindow
        assertEquals(Color(0xFF14B8A6).toArgb(), window().getPixel(own.left.toInt() + 1, own.top.toInt() + 1))
    }

    @Test
    fun `3_C12 2_C9 the rail's avatar is a square, and the ring round its row lies inside the row`() {
        val avatar = FocusRequester()
        show {
            Box(Modifier.fillMaxSize().background(ChinoBg)) {
                TvRail(
                    current = RailItem.Home, open = true, account = alex, bell = null, moreShown = false, onItem = {},
                    item = { if (it == RailItem.Avatar) Modifier.focusRequester(avatar) else Modifier },
                )
            }
        }
        // A screen reader hears the account's name, and nothing of the
        // square's letters.
        val row = compose.onNode(hasContentDescription("Alex Urban")).fetchSemanticsNode().boundsInWindow
        compose.onAllNodes(hasText("au")).assertCountEquals(0)
        // The 32-dp square in the middle of the row's 40-dp cell, in the TV's
        // dp of 2 px.
        val square = Rect(row.left + 8f, row.center.y - 32f, row.left + 72f, row.center.y + 32f)
        fun assertSquareDrawn(drawn: Bitmap) {
            for (x in listOf(square.left + 1f, square.right - 2f)) for (y in listOf(square.top + 1f, square.bottom - 2f)) {
                assertEquals("the square's corner $x, $y", Color(0xFF9E86FF).toArgb(), drawn.getPixel(x.toInt(), y.toInt()))
            }
        }
        assertSquareDrawn(window())
        compose.runOnIdle { avatar.requestFocus() }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        // Focused: the row's ring, 3 dp inside its left edge, the square
        // whole within it; nothing of the ring left of the row.
        val drawn = window()
        assertEquals("the ring inside the row's edge", ChinoFocus.Ring.toArgb(), drawn.getPixel((row.left + 3f).toInt(), row.center.y.toInt()))
        assertTrue("no ring outside the row", drawn.getPixel((row.left - 3f).toInt(), row.center.y.toInt()) != ChinoFocus.Ring.toArgb())
        assertSquareDrawn(drawn)
    }

    @Composable
    private fun Sizes() = Row(
        Modifier.background(ChinoBg).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Where they are: the old top bar's size, the account page, the
        // question before an account leaves the TV, who's watching.
        val sizes: List<Dp> = listOf(36.dp, 64.dp, 72.dp, 120.dp)
        sizes.forEach { Avatar(alex.displayName, alex.email, it) }
        // An accent above and a descender below: the letters' whole height.
        sizes.forEach { Avatar("\u00C9lodie Gray", "", it) }
    }

    @Test
    fun `3_C12 the initials in the mono face, lowercase and whole at every size and text size`() {
        show { Sizes() }
        compose.onRoot().captureRoboImage("src/test/screenshots/avatar_sizes.png", roborazziOptions = options)
        // In the TV's dp, of 2 px: the design system's least for a label.
        val letters = compose.onAllNodes(hasText("\u00E9g"), useUnmergedTree = true).assertCountEquals(4)
        val heights = letters.fetchSemanticsNodes().map { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
            val layout = results.single()
            assertTrue("the letters' whole height in ${layout.size}", !layout.didOverflowHeight)
            assertTrue("both letters in ${layout.size}", layout.getLineRight(0) - layout.getLineLeft(0) <= layout.size.width)
            with(layout.layoutInput) {
                with(density) {
                    assertTrue("a line as high as the letters", style.lineHeight.toPx() >= 1.32f * style.fontSize.toPx())
                    style.fontSize.toPx() / 2f
                }
            }
        }
        assertTrue("the initials' sizes $heights", heights.all { it >= 14f - 0.01f })

        val drawn = window()
        fontScale = 2f
        compose.waitForIdle()
        assertTrue("a larger text size leaves the initials in their square", drawn.sameAs(window()))
    }

    @Test
    fun `3_C12 a screen reader hears whose avatar it is, not its letters`() {
        show { Avatar(alex.displayName, alex.email) }
        // The merged tree is the one a screen reader is given.
        compose.onAllNodes(hasContentDescription("Avatar for Alex Urban")).assertCountEquals(1)
        compose.onAllNodes(hasText("au")).assertCountEquals(0)
    }

    @Test
    fun `3_C13 no picture is asked for, with an email address or without`() {
        show {
            Row {
                Avatar(alex.displayName, alex.email)
                Avatar(anna.displayName, "")
            }
        }
        window()
        assertEquals("pictures asked for", emptyList<Any>(), asked)
    }

    private companion object {
        val options = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.02f),
                resultValidator = { it.pixelDifferences <= it.pixelCount * 0.005 },
            ),
        )
    }
}
