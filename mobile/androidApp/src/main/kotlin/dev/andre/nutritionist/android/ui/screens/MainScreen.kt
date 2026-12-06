package dev.andre.nutritionist.android.ui.screens

import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import dev.andre.nutritionist.android.ui.festive.FestiveHatCorner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.navigation.AppDestination
import dev.andre.nutritionist.android.ui.components.CompleteProfileBanner
import dev.andre.nutritionist.android.ui.components.FitBottomNavigationBar
import dev.andre.nutritionist.android.ui.components.FitTopBar
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealRecordId
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.dashboard.DiaryUiState
import dev.andre.nutritionist.presentation.model.ActivePlanChipUiModel
import dev.andre.nutritionist.presentation.model.MealRecordUiModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.platform.testTag
import dev.andre.nutritionist.android.ui.components.FitIcons
import kotlinx.datetime.LocalDate

/**
 * Главный экран Дневника питания по макету fitapp_1.
 * Полностью stateless-компонент, принимающий только [DiaryUiState] и коллбэки событий.
 */
@Composable
fun MainScreen(
    state: DiaryUiState,
    onDaySelected: (Long) -> Unit = {},
    onPreviousWeekClick: () -> Unit = {},
    onNextWeekClick: () -> Unit = {},
    onScaleMeal: (MealRecordId, Double) -> Unit = { _, _ -> },
    onGenerateBreakfast: () -> Unit = {},
    onToggleMealSection: (MealType) -> Unit = {},
    onDeleteRecordClick: (MealRecordId) -> Unit = {},
    onToggleFavoriteClick: (MealRecordId) -> Unit = {},
    onMoveRecordToMeal: (MealRecordId, MealType) -> Unit = { _, _ -> },
    onAddMealClick: (MealType) -> Unit = {},
    onMealItemClick: (MealRecordId) -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    hasUnreadNotifications: Boolean = false,
    onPlanDismissClick: (MealPlanTemplateId) -> Unit = {},
    onPlanClick: (MealPlanTemplateId) -> Unit = {},
    onAddPlanClick: () -> Unit = {},
    onPlanPicked: (MealPlanTemplateId) -> Unit = {},
    onPlanPickerDismiss: () -> Unit = {},
    onOpenMyPlans: () -> Unit = {},
    onPlanLongClick: (MealPlanTemplateId) -> Unit = {},
    onPlanDateToggled: (LocalDate) -> Unit = {},
    onPlanMonthShifted: (Int) -> Unit = {},
    onPlanDatesConfirmed: () -> Unit = {},
    onPlanCalendarDismiss: () -> Unit = {},
    onAddNutritionClick: () -> Unit = {},
    onCopyDayClick: () -> Unit = {},
    onCopyDayConfirm: (String) -> Unit = {},
    onCopyDayDismiss: () -> Unit = {},
    onCompleteProfileClick: () -> Unit = {},
    onDestinationSelected: (AppDestination) -> Unit = {},
    onRetryClick: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
    currentDestination: AppDestination = AppDestination.Dashboard,
    /** Замечания тренера о выбранном дне; у них своё состояние. */
    coachNotes: @Composable () -> Unit = {},
    /** Раздел «Упражнения» под приёмами пищи; у него своё состояние. */
    activity: @Composable () -> Unit = {},
) {
    val scrollState = rememberScrollState()
    val extendedColors = FitThemeTokens.colors
    val density = LocalDensity.current

    var draggingEntry by remember { mutableStateOf<MealRecordUiModel?>(null) }
    var dragPointerWindow by remember { mutableStateOf(Offset.Zero) }
    var rootBoundsWindow by remember { mutableStateOf(Rect.Zero) }
    val sectionBoundsWindow = remember { mutableStateMapOf<MealType, Rect>() }

    val hoveredDropTarget: MealType? = remember(draggingEntry, dragPointerWindow, sectionBoundsWindow.toMap()) {
        val current = draggingEntry ?: return@remember null
        sectionBoundsWindow.entries.firstOrNull { (mealType, rect) ->
            mealType != current.mealType && rect.contains(dragPointerWindow)
        }?.key
    }

    LaunchedEffect(draggingEntry != null) {
        if (draggingEntry == null) return@LaunchedEffect
        val edgePx = with(density) { 88.dp.toPx() }
        val stepPx = with(density) { 14.dp.toPx() }
        while (draggingEntry != null) {
            if (rootBoundsWindow != Rect.Zero) {
                when {
                    dragPointerWindow.y < rootBoundsWindow.top + edgePx -> scrollState.scrollBy(-stepPx)
                    dragPointerWindow.y > rootBoundsWindow.bottom - edgePx -> scrollState.scrollBy(stepPx)
                }
            }
            delay(16L)
        }
    }

    state.planCalendar?.let { calendar ->
        PlanCalendarDialog(
            calendar = calendar,
            onDateToggled = onPlanDateToggled,
            onMonthShifted = onPlanMonthShifted,
            onConfirm = onPlanDatesConfirmed,
            onDismiss = onPlanCalendarDismiss,
        )
    }

    state.planPicker?.let { options ->
        PlanPickerDialog(
            options = options,
            onPick = onPlanPicked,
            onDismiss = onPlanPickerDismiss,
            onOpenMyPlans = onOpenMyPlans,
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            FitBottomNavigationBar(
                currentDestination = currentDestination,
                onDestinationSelected = onDestinationSelected,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .onGloballyPositioned { coords -> rootBoundsWindow = coords.boundsInWindow() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
            FitTopBar(
                title = "FitApp",
                onNotificationsClick = onNotificationsClick,
                hasUnread = hasUnreadNotifications,
            )

            when (val content = state.content) {
                DiaryUiState.Content.Loading -> {
                    LinearProgressIndicator(
                        color = extendedColors.emeraldAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                    )
                }
                is DiaryUiState.Content.Error -> {
                    DiaryErrorBanner(
                        message = content.message,
                        onRetryClick = onRetryClick,
                        modifier = Modifier.padding(horizontal = Spacing.medium, vertical = 4.dp),
                    )
                }
                DiaryUiState.Content.Success,
                DiaryUiState.Content.Empty -> Unit
            }

            if (state.showCompleteProfileBanner) {
                Spacer(modifier = Modifier.height(Spacing.small))
                CompleteProfileBanner(
                    onCompleteClick = onCompleteProfileClick,
                    modifier = Modifier.padding(horizontal = Spacing.medium),
                )
            }

            Spacer(modifier = Modifier.height(Spacing.small))

            // 1. Календарь недели с возможностью развернуть на весь месяц и выбрать дату
            FestiveHatCorner(modifier = Modifier.padding(horizontal = Spacing.medium)) {
                DashboardWeekStreakBar(
                    monthYearLabel = state.monthYearLabel,
                    weekNumberLabel = state.weekNumberLabel,
                    weekDays = state.weekDays,
                    selectedDateEpochMs = state.selectedDateEpochMs,
                    loggedDates = state.loggedDates,
                    onDaySelected = onDaySelected,
                    onPreviousWeekClick = onPreviousWeekClick,
                    onNextWeekClick = onNextWeekClick,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Секция «Мои планы»: отмеченные планы и кнопка «+»
            ActivePlansSection(
                plans = state.activePlans,
                onPlanDismissClick = onPlanDismissClick,
                onPlanClick = onPlanClick,
                onPlanLongClick = onPlanLongClick,
                onAddPlanClick = onAddPlanClick,
                modifier = Modifier.padding(horizontal = Spacing.medium),
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Блок «СУТОЧНАЯ НОРМА» с реальными расчётами КБЖУ, стоимости и бюджета
            DashboardNutritionKpiBar(
                summary = state.dailySummary,
                onAddClick = onAddNutritionClick,
                onCopyClick = onCopyDayClick,
                modifier = Modifier.padding(horizontal = Spacing.medium),
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (state.isCopyDayOpen) {
                CopyDayDialog(onConfirm = onCopyDayConfirm, onDismiss = onCopyDayDismiss)
            }

            coachNotes()

            // 4. Секции приёмов пищи (Завтрак, Обед, Ужин, Перекус & Другое)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.medium),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val firstPopulatedSection = state.mealSections.firstOrNull { it.isExpanded && it.entries.isNotEmpty() }
                state.mealSections.forEach { meal ->
                    MealSectionCard(
                        meal = meal,
                        onAddMealClick = onAddMealClick,
                        onScaleMeal = onScaleMeal,
                        onGenerateBreakfast = onGenerateBreakfast,
                        showDeleteHint = meal == firstPopulatedSection,
                        onToggleExpand = onToggleMealSection,
                        onMealItemClick = onMealItemClick,
                        onDeleteRecordClick = onDeleteRecordClick,
                        onToggleFavoriteClick = onToggleFavoriteClick,
                        isDropHighlighted = hoveredDropTarget == meal.type,
                        draggingRecordId = draggingEntry?.id,
                        onItemDragStart = { entry, pointerWindow ->
                            draggingEntry = entry
                            dragPointerWindow = pointerWindow
                        },
                        onItemDragDelta = { delta ->
                            dragPointerWindow += delta
                        },
                        onItemDragEnd = {
                            val current = draggingEntry
                            val target = hoveredDropTarget
                            if (current != null && target != null && target != current.mealType) {
                                onMoveRecordToMeal(current.id, target)
                            }
                            draggingEntry = null
                        },
                        onItemDragCancel = {
                            draggingEntry = null
                        },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            sectionBoundsWindow[meal.type] = coords.boundsInWindow()
                        },
                    )
                }
            }

            Box(modifier = Modifier.padding(horizontal = Spacing.medium, vertical = 14.dp)) { activity() }

            Spacer(modifier = Modifier.height(Spacing.large))
            }

            draggingEntry?.let { floating ->
                val localOffset = dragPointerWindow - rootBoundsWindow.topLeft
                val yPx = (localOffset.y - with(density) { 36.dp.toPx() }).roundToInt()
                val xPx = with(density) { 16.dp.toPx() }.roundToInt()
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, extendedColors.emeraldAccent),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .offset { IntOffset(xPx, yPx) }
                        .fillMaxWidth(0.92f)
                        .zIndex(20f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = floating.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = floating.caloriesLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = extendedColors.emeraldAccent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivePlansSection(
    plans: List<ActivePlanChipUiModel>,
    onPlanDismissClick: (MealPlanTemplateId) -> Unit,
    onPlanClick: (MealPlanTemplateId) -> Unit,
    onPlanLongClick: (MealPlanTemplateId) -> Unit,
    onAddPlanClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.section_my_plans),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Surface(
                onClick = onAddPlanClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
                modifier = Modifier.size(28.dp).testTag("diary_add_plan"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = FitIcons.Plus,
                        contentDescription = stringResource(R.string.diary_add_plan),
                        tint = FitThemeTokens.colors.emeraldAccent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        if (plans.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                plans.forEach { plan ->
                    PlanChip(
                        title = plan.title,
                        isPrimaryAccent = plan.isPrimaryAccent,
                        onDismissClick = { onPlanDismissClick(plan.id) },
                        onClick = { onPlanClick(plan.id) },
                        onLongClick = { onPlanLongClick(plan.id) },
                        modifier = Modifier.testTag("diary_plan_${plan.id.raw}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanPickerDialog(
    options: List<ActivePlanChipUiModel>,
    onPick: (MealPlanTemplateId) -> Unit,
    onDismiss: () -> Unit,
    onOpenMyPlans: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diary_pick_plan_title)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) Text(stringResource(R.string.diary_pick_plan_empty))
                options.forEach { option ->
                    TextButton(onClick = { onPick(option.id) }, modifier = Modifier.fillMaxWidth()) {
                        Text(option.title)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenMyPlans) { Text(stringResource(R.string.diary_open_plans)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun DiaryErrorBanner(
    message: String,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetryClick) {
                Text(
                    text = stringResource(R.string.retry_button),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@Composable
private fun CopyDayDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.diary_copy_day_title)) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text(stringResource(R.string.diary_copy_day_name)) },
                singleLine = true,
                modifier = Modifier.testTag("copy_day_name"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(title) }, enabled = title.isNotBlank(), modifier = Modifier.testTag("copy_day_save")) {
                Text(stringResource(R.string.diary_copy_day_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}
