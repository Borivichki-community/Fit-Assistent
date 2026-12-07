package dev.andre.nutritionist.android.navigation

import dev.andre.nutritionist.android.ui.screens.blocked.BlockedRoute
import dev.andre.nutritionist.android.ui.screens.inbox.InboxRoute
import dev.andre.nutritionist.presentation.inbox.InboxTarget
import dev.andre.nutritionist.presentation.publications.PublicationRef
import dev.andre.nutritionist.android.ui.screens.settings.SettingsRoute
import dev.andre.nutritionist.android.ui.screens.statistics.StatisticsRoute
import dev.andre.nutritionist.android.ui.screens.publications.MyPublicationsRoute
import dev.andre.nutritionist.android.ui.screens.publications.AuthorRoute
import dev.andre.nutritionist.android.ui.screens.notifications.NotificationsRoute
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import dev.andre.nutritionist.domain.model.toOnboardingData
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.dialog
import dev.andre.nutritionist.presentation.dashboard.DiaryViewModel
import dev.andre.nutritionist.android.ui.screens.airecipe.AiRecipeRoute
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import dev.andre.nutritionist.android.auth.AuthEvent
import dev.andre.nutritionist.android.auth.AuthRepository
import dev.andre.nutritionist.android.auth.AuthUiState
import dev.andre.nutritionist.android.auth.AuthViewModel
import dev.andre.nutritionist.android.ui.components.FullScreenLoading
import android.net.Uri
import androidx.navigation.NavType
import androidx.navigation.navArgument
import dev.andre.nutritionist.android.ui.screens.DashboardRoute
import dev.andre.nutritionist.android.ui.screens.MainScreen
import dev.andre.nutritionist.android.ui.screens.ProfileRoute
import dev.andre.nutritionist.android.ui.screens.auth.LoginRoute
import dev.andre.nutritionist.android.ui.screens.auth.SignUpRoute
import dev.andre.nutritionist.android.ui.screens.catalog.CatalogRoute
import dev.andre.nutritionist.android.ui.screens.coaching.ClientDiaryRoute
import dev.andre.nutritionist.android.ui.screens.coaching.CoachWorkspaceRoute
import dev.andre.nutritionist.android.ui.screens.coaching.MealPlansAndPublishRoute
import dev.andre.nutritionist.android.ui.screens.account.AccountRoute
import dev.andre.nutritionist.android.ui.screens.subscriptions.SubscriptionsRoute
import dev.andre.nutritionist.android.ui.screens.coaching.CoachDirectoryRoute
import dev.andre.nutritionist.android.ui.screens.coaching.StudentWorkspaceRoute
import dev.andre.nutritionist.android.ui.screens.onboarding.RegistrationWizardRoute
import dev.andre.nutritionist.android.ui.screens.productdetail.ProductDetailRoute
import dev.andre.nutritionist.android.ui.screens.recipedetail.RecipeDetailRoute
import dev.andre.nutritionist.android.ui.screens.role.RoleSelectionRoute
import dev.andre.nutritionist.domain.model.CardLink
import dev.andre.nutritionist.domain.model.EntrySourceType
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.domain.model.MealRecord
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.domain.model.Product
import dev.andre.nutritionist.domain.model.ProductId
import dev.andre.nutritionist.domain.model.RecipeId
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.domain.model.UserRole
import dev.andre.nutritionist.presentation.catalog.CatalogLaunchMode
import dev.andre.nutritionist.presentation.addmeal.NewCardKind
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import dev.andre.nutritionist.presentation.profile.ProfileEvent
import dev.andre.nutritionist.presentation.profile.ProfileNews
import dev.andre.nutritionist.presentation.profile.ProfileViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import android.os.Bundle
import androidx.navigation.NavController
import dev.andre.nutritionist.presentation.mealplans.MealPlansNews
import dev.andre.nutritionist.domain.usecase.MealPlanPlacement
import dev.andre.nutritionist.domain.model.NutritionFacts
import kotlin.time.Clock

@Composable
fun AppNavHost(
    navController: NavHostController,
    startDestination: Any = AppDestination.Auth.route,
    modifier: Modifier = Modifier,
    authViewModel: AuthViewModel = koinViewModel(),
    authRepository: AuthRepository = koinInject(),
    openNotificationsRequested: Boolean = false,
    onNotificationsOpened: () -> Unit = {},
    openInboxRequested: Boolean = false,
    onInboxOpened: () -> Unit = {},
    onMainScreenShown: () -> Unit = {},
    cardLink: CardLink? = null,
    onCardLinkOpened: (CardLink) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var roleSwitchInProgress by remember { mutableStateOf(false) }
    val switchRole: (UserRole) -> Unit = { role ->
        if (!roleSwitchInProgress) {
            val workspace = navController.currentBackStackEntry
            roleSwitchInProgress = true
            scope.launch {
                try {
                    authRepository.setUserRole(role)
                    if (navController.currentBackStackEntry == workspace) navController.popBackStack()
                } finally {
                    roleSwitchInProgress = false
                }
            }
        }
    }
    val navigateTab: (AppDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(AppDestination.Dashboard.route) { saveState = destination != AppDestination.Dashboard }
            launchSingleTop = true
            restoreState = destination != AppDestination.Dashboard
        }
    }
    val currentEntry by navController.currentBackStackEntryAsState()
    val isAiRecipeVisible = currentEntry?.destination?.route == AppDestination.AiRecipe.pattern
    LaunchedEffect(currentEntry?.destination?.route == AppDestination.Dashboard.route) {
        if (currentEntry?.destination?.route == AppDestination.Dashboard.route) onMainScreenShown()
    }
    val openInbox = { navController.navigate(AppDestination.Inbox.route) { launchSingleTop = true } }
    // Нажатие на системное уведомление ведёт на нужный экран уже после входа и загрузки дневника.
    LaunchedEffect(openNotificationsRequested, openInboxRequested, currentEntry) {
        val route = currentEntry?.destination?.route
        val isReady = route != null && route != AppDestination.Auth.route &&
            route != AppDestination.PostAuth.route && authRepository.isAuthenticated()
        if (isReady && openInboxRequested) {
            onInboxOpened()
            openInbox()
        }
        if (isReady && openNotificationsRequested) {
            onNotificationsOpened()
            navController.navigate(AppDestination.Notifications.route) { launchSingleTop = true }
        }
    }
    // Ссылка открывается поверх рабочего экрана: вход, выбор роли и анкета не прерываются.
    LaunchedEffect(cardLink, currentEntry) {
        val link = cardLink ?: return@LaunchedEffect
        val route = currentEntry?.destination?.route ?: return@LaunchedEffect
        if (route in routesBeforeStart || !authRepository.isAuthenticated()) return@LaunchedEffect
        onCardLinkOpened(link)
        navController.navigate(destinationOf(link).route)
    }
    val openAuthor: (UserId) -> Unit = { authorId ->
        navController.navigateOnce(AppDestination.Author(authorId).route) { launchSingleTop = true }
    }
    val openPublication: (PublicationRef) -> Unit = { ref ->
        navController.navigateOnce(
            when (ref) {
                is PublicationRef.Recipe -> AppDestination.RecipeDetail(recipeId = ref.id.raw).route
                is PublicationRef.Product -> AppDestination.ProductDetail(productId = ref.id.raw).route
            },
        )
    }
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val isLoggingOut = authState.content is AuthUiState.Content.Loading
    var pendingPickedIngredient by remember { mutableStateOf<Product?>(null) }
    var pendingDeletedMealRecord by remember { mutableStateOf<MealRecord?>(null) }
    val destinationRoute = when (startDestination) {
        is AppDestination -> startDestination.route
        is String -> startDestination
        else -> startDestination.toString()
    }
    val observedAuthState by authRepository.observeAuthState().collectAsStateWithLifecycle(
        initialValue = authRepository.isAuthenticated(),
    )
    var wasAuthenticated by remember { mutableStateOf(observedAuthState) }
    LaunchedEffect(observedAuthState) {
        if (wasAuthenticated && !observedAuthState) {
            val currentRoute = navController.currentBackStackEntry?.destination?.route
            if (currentRoute != AppDestination.Auth.route && currentRoute != AppDestination.SignUp.route) {
                navController.navigate(AppDestination.Auth.route) {
                    popUpTo(0) { inclusive = true }
                }
            }
        }
        wasAuthenticated = observedAuthState
    }

    NavHost(
        navController = navController,
        startDestination = destinationRoute,
        modifier = modifier,
    ) {
        composable(AppDestination.Auth.route) {
            LoginRoute(
                onLoginSuccess = {
                    navController.navigate(AppDestination.PostAuth.route) {
                        popUpTo(AppDestination.Auth.route) { inclusive = true }
                    }
                },
                onNavigateToSignUp = {
                    navController.navigateOnce(AppDestination.SignUp.route)
                },
                viewModel = authViewModel,
            )
        }
        composable(AppDestination.PostAuth.route) {
            PostAuthRoute(
                viewModel = authViewModel,
                onDestination = { destination ->
                    navController.navigate(destination.route) {
                        popUpTo(AppDestination.PostAuth.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(AppDestination.SignUp.route) {
            SignUpRoute(
                onRegistrationSuccess = { _ ->
                    navController.navigate(AppDestination.RoleSelection.route) {
                        popUpTo(AppDestination.Auth.route) { inclusive = true }
                    }
                },
                onNavigateBack = navController.rememberBack(),
                viewModel = authViewModel,
            )
        }
        composable(AppDestination.RoleSelection.route) {
            RoleSelectionRoute(
                onNavigateToOnboarding = {
                    // Выбор роли остаётся под анкетой: можно вернуться и выбрать другую роль.
                    navController.navigate(AppDestination.Registration.route)
                },
                onNavigateToDashboard = {
                    navController.navigate(AppDestination.Dashboard.route) {
                        popUpTo(AppDestination.RoleSelection.route) { inclusive = true }
                    }
                },
                authRepository = authRepository,
            )
        }
        composable(AppDestination.Dashboard.route) {
            DashboardRoute(
                isAiRecipeVisible = isAiRecipeVisible,
                onNotificationsClick = openInbox,
                pendingDeletedRecord = pendingDeletedMealRecord,
                onPendingDeletedRecordConsumed = { pendingDeletedMealRecord = null },
                onNavigateToAiGenerator = { slot, date, calories -> navController.navigateOnce(AppDestination.AiRecipe(slot, date, calories).route) { launchSingleTop = true } },
                onNavigateToAiPlan = { date, calories -> navController.navigateOnce(AppDestination.AiRecipe(MealType.LUNCH, date, calories, isPlan = true).route) { launchSingleTop = true } },
                onOpenPlan = { planId -> navController.navigateOnce(AppDestination.MealPlans(planId).route) },
                onCreateCard = { kind, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        newCardRoute(kind, mealType, dateEpochMs, planId = null, dayNumber = 1),
                    )
                },
                onNavigateToCatalog = { tab, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        AppDestination.Catalog(
                            mode = AppDestination.Catalog.MODE_PICK_DIARY,
                            tab = tab,
                            mealType = mealType,
                            dateEpochMs = dateEpochMs,
                        ).route,
                    )
                },
                onEditMealRecord = { entry, dateEpochMs ->
                    val dest = when (entry.sourceType) {
                        EntrySourceType.RECIPE -> AppDestination.RecipeDetail(
                            recipeId = entry.sourceId,
                            isEditable = true,
                            mealRecordId = entry.id.raw,
                            weightGrams = entry.weightGrams,
                            mealType = entry.mealType,
                            dateEpochMs = dateEpochMs,
                        )
                        EntrySourceType.PRODUCT,
                        EntrySourceType.CUSTOM,
                        EntrySourceType.UNSPECIFIED,
                        -> AppDestination.ProductDetail(
                            productId = entry.sourceId,
                            isEditable = true,
                            mealRecordId = entry.id.raw,
                            weightGrams = entry.weightGrams,
                            mealType = entry.mealType,
                            dateEpochMs = dateEpochMs,
                        )
                    }
                    navController.navigateOnce(dest.route)
                },
                onNavigateToRegistration = {
                    navController.navigateOnce(AppDestination.Registration.route)
                },
                onDestinationSelected = navigateTab,
            )
        }
        dialog(
            route = AppDestination.AiRecipe.pattern,
            arguments = listOf(
                navArgument("plan") { type = NavType.StringType; defaultValue = "" },
                navArgument("day") { type = NavType.IntType; defaultValue = 1 },
                navArgument("days") { type = NavType.IntType; defaultValue = 0 },
            ),
            dialogProperties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            val slot = requireNotNull(args.getString("slot"))
            val isPlan = slot == AppDestination.AiRecipe.PLAN_SLOT
            val planTarget = planPlacement(args, MealType.entries.firstOrNull { it.name == slot })
            // Остаток дня берётся из дневника, из которого открыли генератор; для плана он не нужен.
            val planId = args.getString("plan")?.takeIf { it.isNotBlank() }?.let(Uri::decode)
            val planDays = planId?.takeIf { isPlan && args.getInt("days", 0) > 0 }?.let {
                dev.andre.nutritionist.presentation.airecipe.PlanDaysTarget(
                    planId = MealPlanTemplateId(it),
                    startDay = args.getInt("day", 1),
                    durationDays = args.getInt("days", 1),
                )
            }
            val remaining = if (planTarget == null && planDays == null) {
                val diaryEntry = remember(entry) { requireNotNull(navController.previousBackStackEntry) }
                val diary: DiaryViewModel = koinViewModel(viewModelStoreOwner = diaryEntry)
                val diaryState by diary.state.collectAsStateWithLifecycle()
                diaryState.dailySummary.remainingNutrition
            } else {
                NutritionFacts.ZERO
            }
            AiRecipeRoute(
                if (isPlan) MealType.LUNCH else MealType.valueOf(slot),
                requireNotNull(args.getString("date")).toLong(),
                requireNotNull(args.getString("calories")).toInt(),
                onBackClick = navController.rememberBack(),
                onRecipeAdded = navController.rememberBack(),
                remainingNutrition = remaining,
                isPlan = isPlan,
                planTarget = planTarget,
                planDays = planDays,
            )
        }
        composable(AppDestination.Registration.route) {
            val profileViewModel: ProfileViewModel = koinViewModel()
            var isSavingProfile by remember { mutableStateOf(false) }
            val currentUserId = authRepository.getUserId() ?: UserId("testuser")
            val userDisplayName = remember(authRepository) { authRepository.getUserDisplayName() }
            // Уже сохранённые данные подставляются в анкету, чтобы при правке не вводить всё заново.
            val profileRepository: dev.andre.nutritionist.domain.repository.ProfileRepository = koinInject()
            val appSettings: dev.andre.nutritionist.domain.settings.AppSettingsRepository = koinInject()
            val savedProfile by produceState<Pair<Boolean, dev.andre.nutritionist.domain.model.Profile?>>(
                initialValue = false to null,
                key1 = currentUserId,
            ) {
                value = true to runCatching { profileRepository.getProfile(currentUserId) }.getOrNull()
            }

            LaunchedEffect(profileViewModel) {
                profileViewModel.news.collect { news ->
                    when (news) {
                        ProfileNews.ProfileSaved -> {
                            isSavingProfile = false
                            // После регистрации назад возвращаться некуда: чистим и выбор роли, и анкету.
                            val hasRoleStep = runCatching {
                                navController.getBackStackEntry(AppDestination.RoleSelection.route)
                            }.isSuccess
                            navController.navigate(AppDestination.Dashboard.route) {
                                popUpTo(
                                    if (hasRoleStep) AppDestination.RoleSelection.route else AppDestination.Registration.route,
                                ) { inclusive = true }
                            }
                        }
                        is ProfileNews.ShowSnackbar -> {
                            isSavingProfile = false
                        }
                        is ProfileNews.NavigateToEdit -> Unit
                    }
                }
            }

            if (isSavingProfile || !savedProfile.first) {
                FullScreenLoading()
            } else {
                RegistrationWizardRoute(
                    initialData = dev.andre.nutritionist.domain.model.OnboardingData(
                        firstName = userDisplayName ?: "",
                        age = appSettings.settings.value.ages[currentUserId.raw].orEmpty(),
                    ).let { base -> savedProfile.second?.toOnboardingData(base) ?: base },
                    onFinish = { onboardingData ->
                        isSavingProfile = true
                        scope.launch {
                            appSettings.update { it.copy(ages = it.ages + (currentUserId.raw to onboardingData.age)) }
                        }
                        profileViewModel.dispatch(
                            ProfileEvent.Ui.SaveOnboardingProfile(
                                data = onboardingData,
                                userId = currentUserId,
                            ),
                        )
                    },
                    onNavigateBack = navController.rememberBack(),
                )
            }
        }
        composable(AppDestination.Profile.route) {
            val currentUserId = authRepository.getUserId() ?: UserId("testuser")
            ProfileRoute(
                userId = currentUserId,
                isLoggingOut = isLoggingOut,
                authViewModel = authViewModel,
                onCreateProfileClick = {
                    navController.navigateOnce(AppDestination.Registration.route)
                },
                onLogoutClick = {
                    authViewModel.dispatch(AuthEvent.Ui.LogoutClicked)
                },
                onLogoutSuccess = {
                    navController.navigate(AppDestination.Auth.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateBack = navController.rememberBack(),
                onDestinationSelected = navigateTab,
                onOpenCoachModeClick = {
                    navController.navigateOnce(AppDestination.CoachStudents.route) {
                        launchSingleTop = true
                    }
                },
                onOpenStudentModeClick = {
                    navController.navigateOnce(AppDestination.StudentCoaching.route) {
                        launchSingleTop = true
                    }
                },
                onSettingsClick = {
                    navController.navigateOnce(AppDestination.Settings.route) { launchSingleTop = true }
                },
                onNotificationsClick = {
                    navController.navigateOnce(AppDestination.Notifications.route) { launchSingleTop = true }
                },
                onOpenPublicationsClick = {
                    navController.navigateOnce(AppDestination.MyPublications.route) { launchSingleTop = true }
                },
                onInboxClick = openInbox,
                onEditAccountClick = { navController.navigateOnce(AppDestination.Account.route) { launchSingleTop = true } },
                onOpenSubscriptionsClick = {
                    navController.navigateOnce(AppDestination.Subscriptions.route) { launchSingleTop = true }
                },
            )
        }
        composable(AppDestination.Account.route) {
            AccountRoute(
                onBackClick = navController.rememberBack(),
                currentRole = remember(authRepository) { authRepository.getUserRole() },
                onRoleChange = { role ->
                    scope.launch {
                        authRepository.setUserRole(role)
                        // Начальный экран зависит от роли: открываем его заново.
                        navController.navigate(AppDestination.PostAuth.route) { popUpTo(0) { inclusive = true } }
                    }
                },
                onEditSurvey = { navController.navigateOnce(AppDestination.Registration.route) { launchSingleTop = true } },
            )
        }
        composable(AppDestination.Subscriptions.route) {
            SubscriptionsRoute(onBackClick = navController.rememberBack(), onOpenAuthor = openAuthor)
        }
        composable(AppDestination.Settings.route) {
            // Выход идёт тем же путём, что и из профиля: после него сработает переход на экран входа.
            SettingsRoute(
                onBackClick = navController.rememberBack(),
                onLogoutClick = { authViewModel.dispatch(AuthEvent.Ui.LogoutClicked) },
                onOpenBlocked = { navController.navigateOnce(AppDestination.Blocked.route) { launchSingleTop = true } },
            )
        }
        composable(AppDestination.Blocked.route) {
            BlockedRoute(onBackClick = navController.rememberBack())
        }
        composable(AppDestination.Notifications.route) {
            NotificationsRoute(onBackClick = navController.rememberBack())
        }
        composable(AppDestination.Inbox.route) {
            val currentUserId = authRepository.getUserId() ?: return@composable
            InboxRoute(
                userId = currentUserId,
                onBackClick = navController.rememberBack(),
                onOpen = { target ->
                    val destination = when (target) {
                        InboxTarget.COACH_CLIENTS -> AppDestination.CoachStudents
                        InboxTarget.CLIENT_COACHES -> AppDestination.StudentCoaching
                        InboxTarget.CLIENT_PLANS -> AppDestination.StudentPlans
                    }
                    navController.navigateOnce(destination.route) { launchSingleTop = true }
                },
            )
        }
        composable(AppDestination.MyPublications.route) {
            MyPublicationsRoute(onBackClick = navController.rememberBack(), onOpen = openPublication)
        }
        composable(
            route = AppDestination.Author.pattern,
            arguments = listOf(navArgument("authorId") { type = NavType.StringType }),
        ) { entry ->
            val authorId = requireNotNull(entry.arguments?.getString("authorId")) { "authorId argument is required" }
            AuthorRoute(
                authorId = UserId(Uri.decode(authorId)),
                onBackClick = navController.rememberBack(),
                onOpen = openPublication,
            )
        }
        composable(AppDestination.CoachStudents.route) {
            val currentUserId = authRepository.getUserId() ?: return@composable
            CoachWorkspaceRoute(
                coachUserId = currentUserId,
                onNotificationsClick = openInbox,
                displayName = authRepository.getUserDisplayName(),
                email = authRepository.getUserEmail(),
                onSwitchRole = { switchRole(UserRole.CLIENT) },
                onBackClick = navController.rememberBack(),
                onOpenRecipe = { recipeId ->
                    navController.navigateOnce(AppDestination.RecipeDetail(recipeId = recipeId.raw).route)
                },
                onOpenProduct = { productId ->
                    navController.navigateOnce(AppDestination.ProductDetail(productId = productId.raw).route)
                },
                onAddFromCatalog = navController::openPlanCatalog,
                onGenerateDays = navController::openPlanGenerator,
                onAddWithAi = navController::openPlanDish,
                onCreateCard = { placement, kind ->
                    navController.navigateOnce(
                        newCardRoute(kind, placement.meal, dateEpochMs = 0L, placement.plans.first(), placement.dayNumber),
                    )
                },
                onDiaryAi = navController::openDiaryAi,
                onDiaryCatalog = navController::openDiaryCatalog,
                onDiaryNewCard = navController::openDiaryNewCard,
                onDiaryEditRecord = navController::openRecordEditor,
            )
        }
        composable(AppDestination.StudentCoaching.route) {
            val currentUserId = authRepository.getUserId() ?: return@composable
            StudentWorkspaceRoute(
                studentUserId = currentUserId,
                onSwitchRole = { switchRole(UserRole.COACH) },
                onBackClick = navController.rememberBack(),
                onNavigateToMealPlan = { planId ->
                    navController.navigateOnce(AppDestination.MealPlans(planId).route)
                },
                onOpenCoachDirectory = {
                    navController.navigateOnce(AppDestination.CoachDirectory.route)
                },
            )
        }
        composable(AppDestination.CoachDirectory.route) {
            CoachDirectoryRoute(
                onBackClick = navController.rememberBack(),
                onOpenCoach = openAuthor,
            )
        }
        composable(AppDestination.StudentPlans.route) {
            val currentUserId = authRepository.getUserId() ?: return@composable
            StudentWorkspaceRoute(
                startWithPlans = true,
                studentUserId = currentUserId,
                onSwitchRole = { switchRole(UserRole.COACH) },
                onBackClick = navController.rememberBack(),
                onNavigateToMealPlan = { planId ->
                    navController.navigateOnce(AppDestination.MealPlans(planId).route)
                },
                onOpenCoachDirectory = {
                    navController.navigateOnce(AppDestination.CoachDirectory.route)
                },
            )
        }
        composable(
            route = AppDestination.CoachStudentMenu.pattern,
            arguments = listOf(navArgument("studentId") { type = NavType.StringType }),
        ) { entry ->
            val rawStudentId = requireNotNull(entry.arguments?.getString("studentId")) {
                "studentId argument is required"
            }
            val coachId = authRepository.getUserId() ?: return@composable
            ClientDiaryRoute(
                coachId = coachId,
                studentId = UserId(Uri.decode(rawStudentId)),
                onBackClick = navController.rememberBack(),
                onNavigateToMealPlans = {
                    navController.navigateOnce(AppDestination.CoachStudents.route)
                },
                onOpenRecipe = { recipeId ->
                    navController.navigateOnce(AppDestination.RecipeDetail(recipeId = recipeId.raw).route)
                },
                onOpenProduct = { productId ->
                    navController.navigateOnce(AppDestination.ProductDetail(productId = productId.raw).route)
                },
                onNavigateToAiGenerator = navController::openDiaryAi,
                onNavigateToCatalog = navController::openDiaryCatalog,
                onCreateCard = navController::openDiaryNewCard,
                onEditRecord = navController::openRecordEditor,
            )
        }
        composable(
            route = AppDestination.MealPlans.pattern,
            arguments = listOf(
                navArgument("planId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
        ) { entry ->
            val currentUserId = authRepository.getUserId() ?: UserId("testuser")
            val isCoach = authRepository.getUserRole() == UserRole.COACH
            val rawPlanId = entry.arguments?.getString("planId")
                ?.takeIf { it.isNotBlank() }
                ?.let(Uri::decode)
            MealPlansAndPublishRoute(
                userId = currentUserId,
                isCoach = isCoach,
                initialPlanId = rawPlanId?.let(::MealPlanTemplateId),
                onDestinationSelected = navigateTab.takeIf { rawPlanId == null },
                onBackClick = navController.rememberBack(),
                onOpenRecipe = { recipeId ->
                    navController.navigateOnce(
                        AppDestination.RecipeDetail(recipeId = recipeId.raw, isEditable = true).route,
                    )
                },
                onOpenProduct = { productId ->
                    navController.navigateOnce(
                        AppDestination.ProductDetail(productId = productId.raw, isEditable = true).route,
                    )
                },
                onAddFromCatalog = navController::openPlanCatalog,
                onGenerateDays = navController::openPlanGenerator,
                onAddWithAi = navController::openPlanDish,
                onCreateCard = { placement, kind ->
                    navController.navigateOnce(
                        newCardRoute(kind, placement.meal, dateEpochMs = 0L, placement.plans.first(), placement.dayNumber),
                    )
                },
            )
        }
        composable(AppDestination.Recipes.route) {
            CatalogRoute(
                mode = CatalogLaunchMode.Browse,
                initialTab = CatalogTab.ALL_DISHES,
                onDestinationSelected = navigateTab,
                onNavigateToAuthor = { navController.navigateOnce(AppDestination.Author(it).route) },
                onNavigateToProductDetail = { productId, isEditable, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        AppDestination.ProductDetail(
                            productId = productId?.raw,
                            isEditable = isEditable,
                            mealType = mealType,
                            dateEpochMs = dateEpochMs,
                        ).route,
                    )
                },
                onNavigateToRecipeDetail = { recipeId, isEditable, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        AppDestination.RecipeDetail(
                            recipeId = recipeId?.raw,
                            isEditable = isEditable,
                            mealType = mealType,
                            dateEpochMs = dateEpochMs,
                        ).route,
                    )
                },
            )
        }

        composable(
            route = AppDestination.Catalog.pattern,
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType; defaultValue = AppDestination.Catalog.MODE_BROWSE },
                navArgument("tab") { type = NavType.StringType; defaultValue = CatalogTab.ALL_DISHES.name },
                navArgument("mealType") { type = NavType.StringType; defaultValue = "" },
                navArgument("date") { type = NavType.LongType; defaultValue = 0L },
                navArgument("plan") { type = NavType.StringType; defaultValue = "" },
                navArgument("day") { type = NavType.IntType; defaultValue = 1 },
            ),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            val rawMode = args.getString("mode") ?: AppDestination.Catalog.MODE_BROWSE
            val rawTab = args.getString("tab") ?: CatalogTab.ALL_DISHES.name
            val rawMeal = args.getString("mealType").orEmpty()
            val dateEpochMs = args.getLong("date")
            val tab = CatalogTab.entries.firstOrNull { it.name == rawTab } ?: CatalogTab.ALL_DISHES
            val parsedMeal = MealType.entries.firstOrNull { it.name == rawMeal } ?: MealType.LUNCH
            val launchMode = when (rawMode) {
                AppDestination.Catalog.MODE_PICK_DIARY ->
                    CatalogLaunchMode.PickForDiary(mealType = parsedMeal, dateEpochMs = dateEpochMs)
                AppDestination.Catalog.MODE_PICK_PLAN ->
                    CatalogLaunchMode.PickForPlan(mealType = parsedMeal)
                AppDestination.Catalog.MODE_PICK_INGREDIENT ->
                    CatalogLaunchMode.PickIngredient
                else -> CatalogLaunchMode.Browse
            }
            val planTarget = planPlacement(args, parsedMeal)

            val closeCatalog = navController.rememberBack()

            CatalogRoute(
                mode = launchMode,
                initialTab = tab,
                onBackClick = closeCatalog,
                onDestinationSelected = navigateTab,
                onNavigateToProductDetail = { productId, isEditable, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        AppDestination.ProductDetail(
                            productId = productId?.raw,
                            isEditable = isEditable,
                            mealType = mealType,
                            dateEpochMs = dateEpochMs,
                            planId = planTarget?.plans?.firstOrNull(),
                            dayNumber = planTarget?.dayNumber ?: 1,
                        ).route,
                    )
                },
                onNavigateToRecipeDetail = { recipeId, isEditable, mealType, dateEpochMs ->
                    navController.navigateOnce(
                        AppDestination.RecipeDetail(
                            recipeId = recipeId?.raw,
                            isEditable = isEditable,
                            mealType = mealType,
                            dateEpochMs = dateEpochMs,
                            planId = planTarget?.plans?.firstOrNull(),
                            dayNumber = planTarget?.dayNumber ?: 1,
                        ).route,
                    )
                },
                onIngredientPicked = { product ->
                    pendingPickedIngredient = product
                    closeCatalog()
                },
                onNavigateToAuthor = { navController.navigateOnce(AppDestination.Author(it).route) },
            )
        }

        composable(
            route = AppDestination.ProductDetail.pattern,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("editable") { type = NavType.BoolType; defaultValue = false },
                navArgument("mealId") { type = NavType.StringType; defaultValue = "" },
                navArgument("weight") { type = NavType.StringType; defaultValue = "100.0" },
                navArgument("mealType") { type = NavType.StringType; defaultValue = "" },
                navArgument("date") { type = NavType.LongType; defaultValue = 0L },
                navArgument("plan") { type = NavType.StringType; defaultValue = "" },
                navArgument("day") { type = NavType.IntType; defaultValue = 1 },
            ),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            val id = args.getString("id")?.takeIf { it.isNotBlank() }?.let(Uri::decode)?.let(::ProductId)
            val editable = args.getBoolean("editable")
            val mealId = args.getString("mealId")?.takeIf { it.isNotBlank() }?.let(Uri::decode)?.let(::MealRecordId)
            val weight = args.getString("weight")?.toDoubleOrNull()
            val mealType = args.getString("mealType")?.let { raw -> MealType.entries.firstOrNull { it.name == raw } }
            val date = args.getLong("date")
            val diaryPreview = !editable && mealType != null && mealId == null
            ProductDetailRoute(
                productId = id,
                isEditable = editable,
                mealRecordId = mealId,
                initialWeightGrams = weight,
                mealType = mealType,
                dateEpochMs = date,
                isDiaryPreview = diaryPreview,
                planTarget = planPlacement(args, mealType),
                onAddedToPlan = navController::backToPlan,
                onNavigateToAuthor = openAuthor,
                onOpenProduct = { productId ->
                    navController.navigateOnce(
                        AppDestination.ProductDetail(productId = productId.raw, isEditable = true).route,
                    )
                },
                onBackClick = navController.rememberBack(),
                onCompletedAndReturn = {
                    if (diaryPreview) navController.backToDiary()
                    else navController.popBackStack()
                },
            )
        }

        composable(
            route = AppDestination.RecipeDetail.pattern,
            arguments = listOf(
                navArgument("id") { type = NavType.StringType; defaultValue = "" },
                navArgument("editable") { type = NavType.BoolType; defaultValue = false },
                navArgument("mealId") { type = NavType.StringType; defaultValue = "" },
                navArgument("weight") { type = NavType.StringType; defaultValue = "" },
                navArgument("mealType") { type = NavType.StringType; defaultValue = "" },
                navArgument("date") { type = NavType.LongType; defaultValue = 0L },
                navArgument("plan") { type = NavType.StringType; defaultValue = "" },
                navArgument("day") { type = NavType.IntType; defaultValue = 1 },
            ),
        ) { entry ->
            val args = requireNotNull(entry.arguments)
            val id = args.getString("id")?.takeIf { it.isNotBlank() }?.let(Uri::decode)?.let(::RecipeId)
            val editable = args.getBoolean("editable")
            val mealId = args.getString("mealId")?.takeIf { it.isNotBlank() }?.let(Uri::decode)?.let(::MealRecordId)
            val weight = args.getString("weight")?.toDoubleOrNull()
            val mealType = args.getString("mealType")?.let { raw -> MealType.entries.firstOrNull { it.name == raw } }
            val date = args.getLong("date")
            val diaryPreview = !editable && mealType != null && mealId == null
            RecipeDetailRoute(
                recipeId = id,
                isEditable = editable,
                mealRecordId = mealId,
                initialWeightGrams = weight,
                mealType = mealType,
                dateEpochMs = date,
                isDiaryPreview = diaryPreview,
                planTarget = planPlacement(args, mealType),
                onAddedToPlan = navController::backToPlan,
                onOpenRecipe = { recipeId ->
                    navController.navigateOnce(
                        AppDestination.RecipeDetail(recipeId = recipeId.raw, isEditable = true).route,
                    )
                },
                pickedIngredient = pendingPickedIngredient,
                onPickedIngredientConsumed = { pendingPickedIngredient = null },
                onNavigateToIngredient = { productId ->
                    navController.navigateOnce(AppDestination.ProductDetail(productId = productId.raw, isEditable = false).route)
                },
                onNavigateToPickIngredient = {
                    navController.navigateOnce(
                        AppDestination.Catalog(
                            mode = AppDestination.Catalog.MODE_PICK_INGREDIENT,
                            tab = CatalogTab.ALL_DISHES,
                        ).route,
                    )
                },
                onBackClick = navController.rememberBack(),
                onCompletedAndReturn = {
                    if (diaryPreview) navController.backToDiary()
                    else navController.popBackStack()
                },
                onDiaryRecordDeleted = { deletedRecord -> pendingDeletedMealRecord = deletedRecord },
                onNavigateToAuthor = openAuthor,
            )
        }
        composable(AppDestination.Statistics.route) {
            StatisticsRoute(
                onNotificationsClick = openInbox,
                onDestinationSelected = navigateTab,
            )
        }
    }
}

private val routesBeforeStart = setOf(
    AppDestination.Auth.route,
    AppDestination.SignUp.route,
    AppDestination.PostAuth.route,
    AppDestination.RoleSelection.route,
    AppDestination.Registration.route,
)

internal fun destinationOf(link: CardLink): AppDestination = when (link) {
    is CardLink.OfProduct -> AppDestination.ProductDetail(productId = link.id.raw)
    is CardLink.OfRecipe -> AppDestination.RecipeDetail(recipeId = link.id.raw)
    is CardLink.OfProfile -> AppDestination.Author(link.id)
    is CardLink.OfPlan -> AppDestination.MealPlans(link.id)
}

// «+» плана открывает каталог и генератор одинаково из «Моих планов» и из кабинета тренера.
private fun NavController.openPlanCatalog(placement: MealPlanPlacement, tab: CatalogTab) {
    navigateOnce(
        AppDestination.Catalog(
            mode = AppDestination.Catalog.MODE_PICK_PLAN,
            tab = tab,
            mealType = placement.meal,
            planId = placement.plans.first(),
            dayNumber = placement.dayNumber,
        ).route,
    )
}

/** Пустая карточка, которая после сохранения сразу попадёт в выбранный слот дневника или плана. */
private fun newCardRoute(
    kind: NewCardKind,
    mealType: MealType,
    dateEpochMs: Long,
    planId: MealPlanTemplateId?,
    dayNumber: Int,
): String = when (kind) {
    NewCardKind.RECIPE -> AppDestination.RecipeDetail(
        isEditable = true,
        mealType = mealType,
        dateEpochMs = dateEpochMs,
        planId = planId,
        dayNumber = dayNumber,
    ).route
    NewCardKind.PRODUCT -> AppDestination.ProductDetail(
        isEditable = true,
        mealType = mealType,
        dateEpochMs = dateEpochMs,
        planId = planId,
        dayNumber = dayNumber,
    ).route
}

private fun NavController.openPlanDish(placement: MealPlanPlacement, targetCalories: Int) {
    navigateOnce(
        AppDestination.AiRecipe(
            mealType = placement.meal,
            dateEpochMs = Clock.System.now().toEpochMilliseconds(),
            targetCalories = targetCalories,
            planId = placement.plans.first(),
            dayNumber = placement.dayNumber,
        ).route,
    )
}

private fun NavController.openPlanGenerator(request: MealPlansNews.NavigateToPlanGenerator) {
    navigateOnce(
        AppDestination.AiRecipe(
            mealType = MealType.LUNCH,
            dateEpochMs = Clock.System.now().toEpochMilliseconds(),
            targetCalories = request.targetCalories,
            isPlan = true,
            planId = request.planId,
            dayNumber = request.dayNumber,
            planDurationDays = request.durationDays,
        ).route,
    )
}

/** План из аргументов маршрута; null, если блюдо выбирают для дневника или просто смотрят. */
private fun planPlacement(args: Bundle, meal: MealType?): MealPlanPlacement? {
    val planId = args.getString("plan")?.takeIf { it.isNotBlank() }?.let(Uri::decode) ?: return null
    return MealPlanPlacement(
        plans = setOf(MealPlanTemplateId(planId)),
        meal = meal ?: return null,
        dayNumber = args.getInt("day", 1),
    )
}

/**
 * После добавления блюда в план — обратно к плану. Общие планы тренера открыты в его кабинете, а не на
 * экране «Мои планы»: тогда закрываются каталог и карточка, и тренер оказывается там, откуда их открыл.
 */
private fun NavHostController.backToPlan() {
    if (popBackStack(AppDestination.Catalog.pattern, inclusive = true)) return
    if (popBackStack(AppDestination.MealPlans.pattern, inclusive = false)) return
    popBackStack()
}

/** После добавления блюда: в свой дневник, а если блюдо добавлял тренер клиенту - обратно в дневник клиента. */
private fun NavHostController.backToDiary() {
    if (popBackStack(AppDestination.Dashboard.route, inclusive = false)) return
    if (popBackStack(AppDestination.CoachStudentMenu.pattern, inclusive = false)) return
    popBackStack()
}

/** Меню «+» дневника клиента у тренера ведёт туда же, куда меню своего дневника. */
private fun NavHostController.openDiaryAi(slot: MealType, date: Long, calories: Int) {
    navigateOnce(AppDestination.AiRecipe(slot, date, calories).route) { launchSingleTop = true }
}

private fun NavHostController.openDiaryCatalog(tab: CatalogTab, mealType: MealType, dateEpochMs: Long) {
    navigateOnce(
        AppDestination.Catalog(
            mode = AppDestination.Catalog.MODE_PICK_DIARY,
            tab = tab,
            mealType = mealType,
            dateEpochMs = dateEpochMs,
        ).route,
    )
}

/** Запись дневника клиента правится тем же экраном блюда или продукта, что запись своего дневника. */
private fun NavHostController.openRecordEditor(record: MealRecord, dateEpochMs: Long) {
    val dest = when (record.sourceType) {
        EntrySourceType.RECIPE -> AppDestination.RecipeDetail(
            recipeId = record.sourceId,
            isEditable = true,
            mealRecordId = record.id.raw,
            weightGrams = record.weightGrams,
            mealType = record.mealType,
            dateEpochMs = dateEpochMs,
        )
        EntrySourceType.PRODUCT,
        EntrySourceType.CUSTOM,
        EntrySourceType.UNSPECIFIED,
        -> AppDestination.ProductDetail(
            productId = record.sourceId,
            isEditable = true,
            mealRecordId = record.id.raw,
            weightGrams = record.weightGrams,
            mealType = record.mealType,
            dateEpochMs = dateEpochMs,
        )
    }
    navigateOnce(dest.route)
}

private fun NavHostController.openDiaryNewCard(kind: NewCardKind, mealType: MealType, dateEpochMs: Long) {
    navigateOnce(newCardRoute(kind, mealType, dateEpochMs, planId = null, dayNumber = 1))
}
