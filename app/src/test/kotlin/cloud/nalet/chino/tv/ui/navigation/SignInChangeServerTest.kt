package cloud.nalet.chino.tv.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where sign-in's change server goes (3.4.1, 3.4.3, change 3.C23): with an
 * account on the TV to the same change of server settings' change server
 * opens; with nobody on it to the first run's connect; and from who's
 * watching there is no change server at all. The sign-in stands in as a
 * box that presses the change server [signInChangeServer] gives it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-xhdpi")
class SignInChangeServerTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var nav: NavHostController
    private var given: (() -> Unit)? = null

    private fun host(start: String, accountsOnDevice: Boolean) {
        compose.setContent {
            nav = rememberNavController()
            NavHost(nav, startDestination = start) {
                for (route in listOf(Routes.SERVER, Routes.SERVER_CHANGE)) composable(route) {}
                composable(Routes.PICKER) {
                    Box(Modifier.size(40.dp).semantics { contentDescription = "add an account" }.clickable { nav.navigate(Routes.AUTH) })
                }
                composable(Routes.AUTH) {
                    val change = signInChangeServer(nav, accountsOnDevice)
                    given = change
                    Box(Modifier.size(40.dp).semantics { contentDescription = "sign in" }.clickable { change?.invoke() })
                }
            }
        }
        compose.waitForIdle()
    }

    private fun route() = nav.currentBackStackEntry?.destination?.route

    @Test
    fun `3_C23 with an account on the TV change server is the change of server`() {
        host(start = Routes.AUTH, accountsOnDevice = true)
        compose.onNode(hasContentDescription("sign in")).performClick()
        compose.waitForIdle()
        assertEquals(Routes.SERVER_CHANGE, route())
    }

    @Test
    fun `with nobody on the TV change server is the first run's connect`() {
        host(start = Routes.AUTH, accountsOnDevice = false)
        compose.onNode(hasContentDescription("sign in")).performClick()
        compose.waitForIdle()
        assertEquals(Routes.SERVER, route())
    }

    @Test
    fun `sign in opened from who's watching has no change server`() {
        host(start = Routes.PICKER, accountsOnDevice = true)
        compose.onNode(hasContentDescription("add an account")).performClick()
        compose.waitForIdle()
        assertEquals(Routes.AUTH, route())
        assertNull(given)
    }
}
