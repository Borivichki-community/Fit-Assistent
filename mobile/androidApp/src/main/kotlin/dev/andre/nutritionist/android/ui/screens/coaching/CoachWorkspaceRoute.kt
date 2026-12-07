package dev.andre.nutritionist.android.ui.screens.coaching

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

internal enum class CoachingPage {
    CLIENTS,
    PLANS,
    PROFILE,
}

@Composable
internal fun CoachWorkspaceRoute(
    coachUserId: UserId,
    displayName: String?,
    email: String?,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    onNotificationsClick: () -> Unit,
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
    studentsViewModel: CoachStudentsViewModel = koinViewModel(),
) {
    var page by rememberSaveable { mutableStateOf(CoachingPage.CLIENTS) }
    var selectedStudent by rememberSaveable { mutableStateOf<String?>(null) }
    var assignOnOpen by rememberSaveable { mutableStateOf(false) }
    var showClientPlans by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = page == CoachingPage.CLIENTS && selectedStudent != null) {
        if (showClientPlans) showClientPlans = false else selectedStudent = null
    }
    Scaffold(
        bottomBar = {
            CoachingWorkspaceNavigation(
                page = page,
                onPageSelected = {
                    showClientPlans = false
                    page = it
                },
            )
        },
    ) { padding ->
        val contentModifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
        when (page) {
            CoachingPage.CLIENTS -> {
                val student = selectedStudent
                if (student == null) {
                    CoachStudentsRoute(
                        coachUserId = coachUserId,
                        onBackClick = onBackClick,
                        onOpenClient = { studentId, openAssign ->
                            assignOnOpen = openAssign
                            selectedStudent = studentId.raw
                        },
                        onNavigateToMealPlans = { page = CoachingPage.PLANS },
                        modifier = contentModifier,
                        onNotificationsClick = onNotificationsClick,
                        viewModel = studentsViewModel,
                    )
                } else if (showClientPlans) {
                    MealPlansAndPublishRoute(
                        userId = coachUserId,
                        isCoach = true,
                        initialPlanId = null,
                        onBackClick = { showClientPlans = false },
                        modifier = contentModifier,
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
                    )
                } else {
                    ClientDiaryRoute(
                        coachId = coachUserId,
                        studentId = UserId(student),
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
                    )
                }
            }

            CoachingPage.PLANS -> MealPlansAndPublishRoute(
                userId = coachUserId,
                isCoach = true,
                initialPlanId = null,
                onBackClick = onBackClick,
                modifier = contentModifier,
                onOpenRecipe = onOpenRecipe,
                onOpenProduct = onOpenProduct,
                clientPlansOnly = true,
                onAddFromCatalog = onAddFromCatalog,
                onAddWithAi = onAddWithAi,
                onCreateCard = onCreateCard,
                onGenerateDays = onGenerateDays,
            )

            CoachingPage.PROFILE -> CoachingAccountScreen(
                displayName = displayName,
                email = email,
                onBackClick = onBackClick,
                onSwitchRole = onSwitchRole,
                modifier = contentModifier,
                coachCard = { CoachCardRoute(coachUserId) },
            )
        }
    }
}

@Composable
internal fun CoachingWorkspaceNavigation(
    page: CoachingPage,
    onPageSelected: (CoachingPage) -> Unit,
    isCoach: Boolean = true,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.medium, vertical = Spacing.small),
        shape = CircleShape,
        color = coachCardColor,
    ) {
        NavigationBar(
            containerColor = coachCardColor,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            CoachingPage.entries.forEach { destination ->
                val (icon, title) = when (destination) {
                    CoachingPage.CLIENTS -> FitIcons.Coach to if (isCoach) R.string.coaching_mode_coach_title
                    else R.string.coaching_mode_student_title
                    CoachingPage.PLANS -> FitIcons.Meals to if (isCoach) {
                        R.string.coach_shared_plans_tab
                    } else {
                        R.string.coaching_workspace_plans_tab
                    }
                    CoachingPage.PROFILE -> if (isCoach) {
                        FitIcons.Profile to R.string.coach_workspace_profile_tab
                    } else {
                        FitIcons.Statistics to R.string.progress_tab
                    }
                }
                NavigationBarItem(
                    selected = page == destination,
                    onClick = { onPageSelected(destination) },
                    icon = { Icon(imageVector = icon, contentDescription = null) },
                    label = { Text(stringResource(title), style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = coachAccent,
                        selectedTextColor = coachAccent,
                        indicatorColor = coachCardColor,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun CoachingAccountScreen(
    displayName: String?,
    email: String?,
    onBackClick: () -> Unit,
    onSwitchRole: () -> Unit,
    modifier: Modifier = Modifier,
    coachCard: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(Spacing.medium),
        verticalArrangement = Arrangement.spacedBy(Spacing.medium),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = FitIcons.ChevronLeft,
                contentDescription = stringResource(R.string.common_back),
                onClick = onBackClick,
            )
            Text(
                stringResource(R.string.coach_workspace_profile_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(Spacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.medium),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                    Icon(
                        FitIcons.Profile,
                        contentDescription = null,
                        modifier = Modifier.padding(Spacing.medium),
                    )
                }
                Column {
                    val role = stringResource(R.string.coaching_role_coach)
                    Text(displayName ?: email ?: role, style = MaterialTheme.typography.titleLarge)
                    if (email != null && displayName != null) Text(email, style = MaterialTheme.typography.bodyMedium)
                    Text(role, color = MaterialTheme.colorScheme.primary)
                }
            }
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
        coachCard()
    }
}
