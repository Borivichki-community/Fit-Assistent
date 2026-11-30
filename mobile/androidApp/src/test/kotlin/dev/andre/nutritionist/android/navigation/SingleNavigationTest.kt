package dev.andre.nutritionist.android.navigation

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SingleNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    // mutable by design: «назад» каждого показанного экрана, последним — верхнего
    private val backs = mutableListOf<() -> Unit>()

    private fun start() {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController, startDestination = "diary") {
                composable("diary") { Screen("diary") }
                composable("card/{id}") { Screen("card") }
                dialog("menu/{date}") { Screen("menu") }
            }
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Screen(name: String) {
        val back = navController.rememberBack()
        SideEffect { if (back !in backs) backs.add(back) }
        Text(name)
    }

    private fun burstBack() {
        val back = backs.last()
        burst { back() }
    }

    /** Нажатия, накопившиеся за время задержки, выполняются подряд без отрисовки между ними. */
    private fun burst(action: (Int) -> Unit) {
        composeRule.runOnUiThread { repeat(TAPS, action) }
        composeRule.waitForIdle()
    }

    private fun screens(): List<String> =
        navController.currentBackStack.value.mapNotNull { it.destination.route }

    @Test
    fun repeatedTapsOpenOneScreenAndRepeatedBackClosesOne() {
        start()

        burst { navController.navigateOnce("menu/$it") }
        assertEquals(listOf("diary", "menu/{date}"), screens())

        burstBack()
        assertEquals(listOf("diary"), screens())

        burst { navController.navigateOnce("card/$it") }
        assertEquals(listOf("diary", "card/{id}"), screens())
        burst { navController.navigateOnce("card/0") }
        assertEquals(listOf("diary", "card/{id}"), screens())

        // Другая карточка с открытой карточки открывается как обычно.
        burst { navController.navigateOnce("card/2") }
        assertEquals(listOf("diary", "card/{id}", "card/{id}"), screens())

        burstBack()
        assertEquals(listOf("diary", "card/{id}"), screens())
    }

    private companion object {
        const val TAPS = 5
    }
}
