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
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.UserId

@Composable
internal fun StudentWorkspaceRoute(
    studentUserId: UserId,
    displayName: String?,
    email: String?,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    onNavigateToMealPlan: (MealPlanTemplateId?) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(CoachingPage.CLIENTS) }
    Scaffold(
        bottomBar = { CoachingWorkspaceNavigation(page, { page = it }, isCoach = false) },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        when (page) {
            CoachingPage.CLIENTS, CoachingPage.PLANS -> StudentCoachingRoute(
                studentUserId = studentUserId,
                onBackClick = onBackClick,
                onNavigateToMealPlan = onNavigateToMealPlan,
                modifier = contentModifier,
                plansOnly = page == CoachingPage.PLANS,
            )
            CoachingPage.PROFILE -> CoachingAccountScreen(
                displayName = displayName,
                email = email,
                isCoach = false,
                onBackClick = onBackClick,
                onSwitchRole = onSwitchRole,
                modifier = contentModifier,
            )
        }
    }
}
