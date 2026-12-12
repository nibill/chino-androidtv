package cloud.nalet.chino.tv.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import cloud.nalet.chino.tv.ui.theme.ChinoAccent
import cloud.nalet.chino.tv.ui.theme.ChinoBg
import cloud.nalet.chino.tv.ui.theme.ChinoMonoFamily
import cloud.nalet.chino.tv.ui.theme.ChinoSignalGreen
import cloud.nalet.chino.tv.ui.theme.tvDp

/**
 * An account's avatar (the specification, chino, section 3.5.4): a square
 * with the account's initials in the mono face, dark on the account's own
 * colour. It shows no picture and asks nobody for one (3.C13).
 *
 * The initials and the colour are the same in every app ([avatarInitials],
 * [avatarSeed], [avatarColor]), so an account looks the same on the TV, the
 * phone and the web.
 */
@Composable
fun Avatar(
    displayName: String,
    email: String,
    size: Dp = 96.dp,
) {
    // Two fifths of the square, and never under the design system's 14 for a
    // label on a TV. The letters follow the square, which a larger text size
    // leaves as it is.
    val letters = with(LocalDensity.current) { maxOf(size * 0.4f, tvDp(14f)).toSp() }
    Box(
        modifier = Modifier
            .size(size)
            .background(avatarColor(avatarSeed(displayName, email)))
            // A screen reader hears whose avatar it is, never its letters.
            .clearAndSetSemantics { contentDescription = "Avatar for $displayName" },
        contentAlignment = Alignment.Center,
    ) {
        // The initials in the page's colour, as every glyph on a filled colour
        // is.
        Text(
            text = avatarInitials(displayName),
            color = ChinoBg,
            fontFamily = ChinoMonoFamily,
            fontSize = letters,
            fontWeight = FontWeight.SemiBold,
            // Their own, not the body text's: its spacing would push them
            // aside, and its line is lower than the larger ones are.
            letterSpacing = 0.sp,
            lineHeight = letters * 1.5f,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Between two words of a name: blanks, dots, underscores, hyphens. The
 *  Unicode spaces are named, as Java's own \s knows only ASCII's. */
private val BetweenWords = Regex("[\\s\\p{Z}._-]+")

/** An account's initials: the first letters of the first two words of its
 *  name, lowercase whatever the TV's language - "Alex Urban" is "au", "Anna"
 *  is "a"; "?" without a name. */
internal fun avatarInitials(displayName: String): String =
    displayName.split(BetweenWords)
        .filter { it.isNotEmpty() }
        .take(2)
        .joinToString("") { firstCharacter(it).lowercase() }
        .ifEmpty { "?" }

/** A word's first character: both its units where it takes two. */
private fun firstCharacter(word: String): String =
    word.take(if (word.length > 1 && word[0].isHighSurrogate() && word[1].isLowSurrogate()) 2 else 1)

/** What an account's colour is picked by: its email address, however a
 *  sign-in writes it, or its name when it has none. */
internal fun avatarSeed(displayName: String, email: String): String =
    email.trim().lowercase().ifEmpty { displayName.trim() }

/** The avatars' twelve colours. Their order is part of the rule: every app
 *  has the same. */
internal val AvatarPalette = listOf(
    ChinoAccent,        // brand blue
    Color(0xFFFFB454),  // amber
    ChinoSignalGreen,   // emerald
    Color(0xFF9E86FF),  // violet
    Color(0xFFFF6B6B),  // coral
    Color(0xFF14B8A6),  // teal
    Color(0xFFE879F9),  // fuchsia
    Color(0xFFEAB308),  // mustard
    Color(0xFF38BDF8),  // sky
    Color(0xFFF472B6),  // pink
    Color(0xFF4ADE80),  // lime
    Color(0xFFFB923C),  // orange
)

/** The colour of [seed] ([avatarSeed]): its hash over the UTF-16 units, in 32
 *  bits, picks one of the twelve. */
internal fun avatarColor(seed: String): Color {
    val hash = seed.fold(0) { acc, c -> acc * 31 + c.code }
    return AvatarPalette[Math.floorMod(hash, AvatarPalette.size)]
}
