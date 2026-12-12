package dev.andre.nutritionist.android.ui.screens.coaching

import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.presentation.coaching.CoachStudentsViewModel
import dev.andre.nutritionist.presentation.mealplans.MealPlansNews
import org.koin.androidx.compose.koinViewModel

/**
 * Вкладка «Клиенты» нижней панели: список клиентов, дневник выбранного клиента и его планы. Общие планы тренера —
 * в «Моих планах», анкета тренера — в профиле.
 */
@Composable
internal fun CoachWorkspaceRoute(
    coachUserId: UserId,
    onBackClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onDestinationSelected: (AppDestination) -> Unit,
    onOpenSharedPlans: () -> Unit,
    onOpenRecipe: (RecipeId) -> Unit,
    onOpenProduct: (ProductId) -> Unit,
    onAddFromCatalog: (MealPlanPlacement, CatalogTab) -> Unit,
    onAddWithAi: (MealPlanPlacement, Int) -> Unit,
    onCreateCard: (MealPlanPlacement, NewCardKind) -> Unit,
    onGenerateDays: (MealPlansNews.NavigateToPlanGenerator) -> Unit,
    onDiaryAi: (MealType, Long, Int) -> Unit,
    onDiaryCatalog: (CatalogTab, MealType, Long) -> Unit,
    onDiaryNewCard: (NewCardKind, MealType, Long) -> Unit,
    onDiaryEditRecord: (MealRecord, Long) -> Unit,
    onOpenExercise: (dev.andre.nutritionist.domain.model.ExerciseCardId) -> Unit = {},
    onAddExercises: (MealPlanPlacement) -> Unit = {},
    onEditWorkout: (dev.andre.nutritionist.domain.model.ExerciseCardId?, dev.andre.nutritionist.domain.model.ExerciseRecordId) -> Unit = { _, _ -> },
    onAddWorkout: () -> Unit = {},
    /** Аналитика клиента за всё время работы. */
    onOpenAnalytics: (UserId) -> Unit = {},
    studentsViewModel: CoachStudentsViewModel = koinViewModel(),
) {
    var selectedStudent by rememberSaveable { mutableStateOf<String?>(null) }
    var assignOnOpen by rememberSaveable { mutableStateOf(false) }
    var showClientPlans by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = selectedStudent != null) {
        if (showClientPlans) showClientPlans = false else selectedStudent = null
    }
    Scaffold(
        bottomBar = {
            if (selectedStudent == null) FitBottomNavigationBar(AppDestination.CoachStudents, onDestinationSelected)
        },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        val student = selectedStudent
        if (student == null) {
            CoachStudentsRoute(
                coachUserId = coachUserId,
                onBackClick = onBackClick,
                onOpenClient = { studentId, openAssign ->
                    assignOnOpen = openAssign
                    selectedStudent = studentId.raw
                },
                onNavigateToMealPlans = onOpenSharedPlans,
                modifier = contentModifier,
                onNotificationsClick = onNotificationsClick,
                viewModel = studentsViewModel,
            )
        } else if (showClientPlans) {
            // Планы клиента: сверху две кнопки — планы питания и планы упражнений.
            var clientPlanKind by rememberSaveable { mutableStateOf(dev.andre.nutritionist.domain.model.PlanKind.MEAL) }
            androidx.compose.foundation.layout.Column(modifier = contentModifier) {
            PlanKindTabs(clientPlanKind, onSelect = { clientPlanKind = it })
            MealPlansAndPublishRoute(
                planKind = clientPlanKind,
                userId = coachUserId,
                isCoach = true,
                initialPlanId = null,
                onBackClick = { showClientPlans = false },
                modifier = androidx.compose.ui.Modifier.weight(1f),
                onOpenRecipe = onOpenRecipe,
                onOpenProduct = onOpenProduct,
                clientPlansOnly = true,
                clientId = UserId(student),
                // У каждого клиента свой список и свой выбранный план.
                viewModel = koinViewModel(key = "client_plans_$student"),
                onAddFromCatalog = onAddFromCatalog,
                onAddWithAi = onAddWithAi,
                onCreateCard = onCreateCard,
                onGenerateDays = onGenerateDays,
                onOpenExercise = onOpenExercise,
                onAddExercises = onAddExercises,
            )
            }
        } else {
            ClientDiaryRoute(
                coachId = coachUserId,
                studentId = UserId(student),
                onOpenAnalytics = { onOpenAnalytics(UserId(student)) },
                onBackClick = { selectedStudent = null },
                onNavigateToMealPlans = {
                    assignOnOpen = false
                    showClientPlans = true
                },
                modifier = contentModifier,
                openAssign = assignOnOpen,
                onOpenRecipe = onOpenRecipe,
                onOpenProduct = onOpenProduct,
                onNavigateToAiGenerator = onDiaryAi,
                onNavigateToCatalog = onDiaryCatalog,
                onCreateCard = onDiaryNewCard,
                onEditRecord = onDiaryEditRecord,
                onEditWorkout = onEditWorkout,
                onAddWorkout = onAddWorkout,
            )
        }
    }
}
