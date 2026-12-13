package cloud.nalet.chino.tv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Issue 63: how long a play's links must stay signed, and when a 401 on the
 *  media signs anew. */
class SessionTokenTest {
    @Test
    fun `a play needs what is left of the title and half an hour`() {
        val hour = 60L * 60 * 1000
        assertEquals(2 * hour + SESSION_MARGIN_MS, sessionLifeMs(durationMs = 2 * hour, startMs = 0))
        assertEquals(hour / 2 + SESSION_MARGIN_MS, sessionLifeMs(durationMs = 2 * hour, startMs = 3 * hour / 2))
        assertEquals(SESSION_MARGIN_MS, sessionLifeMs(durationMs = hour, startMs = 2 * hour))
    }

    @Test
    fun `a title of no known length is taken to have four hours left`() {
        assertEquals(UNKNOWN_RUNTIME_MS + SESSION_MARGIN_MS, sessionLifeMs(durationMs = null, startMs = 0))
        assertEquals(UNKNOWN_RUNTIME_MS + SESSION_MARGIN_MS, sessionLifeMs(durationMs = 0, startMs = 0))
    }

    @Test
    fun `a 401 signs anew unless the links were signed anew within ten minutes`() {
        assertTrue(signsAnew(null))
        assertFalse(signsAnew(0))
        assertFalse(signsAnew(SIGN_ANEW_WINDOW_MS - 1))
        assertTrue(signsAnew(SIGN_ANEW_WINDOW_MS))
        // A clock that went back is no recent new token.
        assertTrue(signsAnew(-1))
    }
}
