package cloud.nalet.chino.tv.ui.frame

import android.view.KeyEvent as NativeKeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * A layer over a framed screen - a dialog, a menu, a panel - with the
 * remote, as a TV sends its keys: through the activity. While the layer is
 * up no arrow leaves it, a held Left's repeats neither, and the rail stays
 * closed; Back closes it, and the focus is back on what opened it, the rail
 * closed. The layer is what [open] brings that can take the focus.
 */
internal class LayerCheck(private val compose: AndroidComposeTestRule<*, ComponentActivity>) {
    private fun settle() {
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    private fun send(action: Int, code: Int, repeat: Int = 0) {
        compose.runOnUiThread { compose.activity.dispatchKeyEvent(NativeKeyEvent(0L, 0L, action, code, repeat)) }
        settle()
    }

    private fun press(code: Int) {
        send(NativeKeyEvent.ACTION_DOWN, code)
        send(NativeKeyEvent.ACTION_UP, code)
    }

    /** What can take the focus now, by its node. */
    private fun focusables(): Set<Int> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Focused), useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.id }.toSet()

    /** What has the focus, by its node: exactly one thing. */
    private fun focusedNode(): Int {
        val nodes = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("exactly one thing has the focus", 1, nodes.size)
        return nodes.single().id
    }

    private fun panelWidth(): Float = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "views"))
        .fetchSemanticsNode().boundsInRoot.width

    /**
     * [name]: from what has the focus now, [open] brings the layer up. Each
     * arrow, as many times as the layer has places for the focus and once
     * more, and a held Left, keep the focus in it, the rail closed; Back
     * closes it, the focus on its opener.
     */
    fun holds(name: String, open: () -> Unit) {
        settle()
        val opener = focusedNode()
        val before = focusables()
        open()
        settle()
        val layer = focusables() - before
        assertTrue("$name is up, with places for the focus", layer.isNotEmpty())
        assertTrue("$name has the focus", focusedNode() in layer)
        val walk = layer.size + 1
        val keys = List(walk) { NativeKeyEvent.KEYCODE_DPAD_UP } + List(walk) { NativeKeyEvent.KEYCODE_DPAD_DOWN } +
            List(walk) { NativeKeyEvent.KEYCODE_DPAD_LEFT } + List(walk) { NativeKeyEvent.KEYCODE_DPAD_RIGHT } +
            List(walk) { NativeKeyEvent.KEYCODE_DPAD_LEFT }
        for (code in keys) {
            press(code)
            val now = focusables()
            assertTrue("$name stays up after ${NativeKeyEvent.keyCodeToString(code)}", layer.all { it in now })
            assertTrue("after ${NativeKeyEvent.keyCodeToString(code)} the focus is in $name", focusedNode() in layer)
            assertEquals("after ${NativeKeyEvent.keyCodeToString(code)} the rail is closed: 104 dp", 208f, panelWidth(), 1f)
        }
        // A held Left, as from the page's edge: its press and repeats.
        send(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_LEFT)
        for (r in 1..3) send(NativeKeyEvent.ACTION_DOWN, NativeKeyEvent.KEYCODE_DPAD_LEFT, r)
        send(NativeKeyEvent.ACTION_UP, NativeKeyEvent.KEYCODE_DPAD_LEFT)
        assertTrue("after a held Left the focus is in $name", focusedNode() in layer)
        assertEquals("after a held Left the rail is closed", 208f, panelWidth(), 1f)
        press(NativeKeyEvent.KEYCODE_BACK)
        val after = focusables()
        assertFalse("Back closes $name", layer.any { it in after })
        assertEquals("Back from $name: the focus on what opened it", opener, focusedNode())
        assertEquals("and the rail closed", 208f, panelWidth(), 1f)
        assertFalse("the app is not left", compose.activity.isFinishing)
    }
}
