package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.andre.nutritionist.android.ui.screens.progress.ProgressRoute
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId

@Composable
internal fun StudentWorkspaceRoute(
    studentUserId: UserId,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    onNavigateToMealPlan: (MealPlanTemplateId?) -> Unit,
    startWithPlans: Boolean = false,
    onOpenCoachDirectory: () -> Unit = {},
) {
    var page by rememberSaveable {
        mutableStateOf(if (startWithPlans) CoachingPage.PLANS else CoachingPage.CLIENTS)
    }
    Scaffold(
        bottomBar = { CoachingWorkspaceNavigation(page, { page = it }, isCoach = false) },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        when (page) {
            CoachingPage.CLIENTS -> StudentCoachingRoute(
                studentUserId = studentUserId,
                onBackClick = onBackClick,
                modifier = contentModifier,
                onOpenDirectory = onOpenCoachDirectory,
            )
            CoachingPage.PLANS -> AssignedPlansRoute(
                userId = studentUserId,
                onBackClick = onBackClick,
                onBrowseMenus = { onNavigateToMealPlan(null) },
                modifier = contentModifier,
            )
            // У клиента вместо профиля тренерского кабинета — его замеры.
            CoachingPage.PROFILE -> ProgressRoute(
                userId = studentUserId,
                onBackClick = onBackClick,
                onSwitchRole = onSwitchRole,
                modifier = contentModifier,
            )
        }
    }
}
