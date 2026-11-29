package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId

private enum class CoachPage {
    CLIENTS,
    PLANS,
    PROFILE,
}

@Composable
internal fun CoachWorkspaceRoute(
    coachUserId: UserId,
    onBackClick: () -> Unit,
    onOpenRecipe: (RecipeId) -> Unit,
    onOpenProduct: (ProductId) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(CoachPage.CLIENTS) }
    var selectedStudent by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page == CoachPage.CLIENTS && selectedStudent != null) { selectedStudent = null }
    Scaffold(
        bottomBar = {
            CoachWorkspaceNavigation(page = page, onPageSelected = { page = it })
        },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        when (page) {
            CoachPage.CLIENTS -> {
                val student = selectedStudent
                if (student == null) {
                    CoachStudentsRoute(
                        coachUserId = coachUserId,
                        onBackClick = onBackClick,
                        onNavigateToStudentMenu = { selectedStudent = it.raw },
                        onNavigateToMealPlans = { page = CoachPage.PLANS },
                        modifier = contentModifier,
                        showMealPlansShortcut = false,
                    )
                } else {
                    CoachStudentMenuRoute(
                        studentId = UserId(student),
                        onBackClick = { selectedStudent = null },
                        onNavigateToMealPlans = { page = CoachPage.PLANS },
                        modifier = contentModifier,
                    )
                }
            }

            CoachPage.PLANS -> MealPlansAndPublishRoute(
                userId = coachUserId,
                isCoach = true,
                initialPlanId = null,
                onBackClick = onBackClick,
                modifier = contentModifier,
                onOpenRecipe = onOpenRecipe,
                onOpenProduct = onOpenProduct,
                clientPlansOnly = true,
            )

            CoachPage.PROFILE -> CoachProfileScreen(onBackClick, contentModifier)
        }
    }
}

@Composable
private fun CoachWorkspaceNavigation(page: CoachPage, onPageSelected: (CoachPage) -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.medium, vertical = Spacing.small),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            CoachPage.entries.forEach { destination ->
                val (icon, title) = when (destination) {
                    CoachPage.CLIENTS -> FitIcons.Coach to R.string.coaching_mode_coach_title
                    CoachPage.PLANS -> FitIcons.Meals to R.string.coach_workspace_plans
                    CoachPage.PROFILE -> FitIcons.Profile to R.string.coach_workspace_profile_tab
                }
                NavigationBarItem(
                    selected = page == destination,
                    onClick = { onPageSelected(destination) },
                    icon = { Icon(imageVector = icon, contentDescription = null) },
                    label = { Text(stringResource(title), style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun CoachProfileScreen(onBackClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) {
            CircleIconButton(
                icon = FitIcons.ChevronLeft,
                contentDescription = stringResource(R.string.common_back),
                onClick = onBackClick,
            )
            Text(stringResource(R.string.coach_workspace_profile_title), style = MaterialTheme.typography.headlineSmall)
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                Text(stringResource(R.string.coach_workspace_subscription), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.coach_workspace_subscription_description))
            }
        }
    }
}
