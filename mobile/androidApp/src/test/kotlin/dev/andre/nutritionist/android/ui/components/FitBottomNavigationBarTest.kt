package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.theme.FitAssistantTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "ru-w320dp-h700dp")
class FitBottomNavigationBarTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `five tabs remain selectable on a narrow screen and diary is centered and larger`() {
        val destination = mutableStateOf<AppDestination>(AppDestination.Dashboard)
        compose.setContent {
            FitAssistantTheme {
                FitBottomNavigationBar(destination.value, { destination.value = it }, Modifier.width(320.dp))
            }
        }

        val tabs = listOf(
            "coaching" to AppDestination.StudentCoaching,
            "meal_plans" to AppDestination.MealPlans(),
            "dashboard" to AppDestination.Dashboard,
            "statistics" to AppDestination.Statistics,
            "profile" to AppDestination.Profile,
        )
        val bounds = tabs.map { (tag, _) ->
            compose.onNodeWithTag("bottom_nav_$tag").assertIsDisplayed().getUnclippedBoundsInRoot()
        }
        val centers = bounds.map { (it.left.value + it.right.value) / 2 }
        assertTrue(centers.zipWithNext().all { (left, right) -> left < right })
        assertEquals((centers.first() + centers.last()) / 2, centers[2], 1f)
        assertTrue(bounds[2].bottom - bounds[2].top > bounds[1].bottom - bounds[1].top)

        for ((tag, expected) in tabs) {
            compose.onNodeWithTag("bottom_nav_$tag").performClick().assertIsSelected()
            assertEquals(expected, destination.value)
        }
    }
}
