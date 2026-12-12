package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.navigation.AppDestination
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

/** Вкладка «Тренер» нижней панели: свой тренер и поиск тренера. Планы тренера — в «Моих планах», прогресс — в статистике. */
@Composable
internal fun StudentWorkspaceRoute(
    studentUserId: UserId,
    onBackClick: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
    onOpenCoachDirectory: () -> Unit = {},
    onOpenCoachPlans: () -> Unit = {},
    onOpenCoach: (UserId) -> Unit = {},
) {
    Scaffold(
        bottomBar = { FitBottomNavigationBar(AppDestination.StudentCoaching, onDestinationSelected) },
    ) { padding ->
        StudentCoachingRoute(
            studentUserId = studentUserId,
            onBackClick = onBackClick,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            onOpenDirectory = onOpenCoachDirectory,
            onOpenCoachPlans = onOpenCoachPlans,
            onOpenCoach = onOpenCoach,
        )
    }
}
