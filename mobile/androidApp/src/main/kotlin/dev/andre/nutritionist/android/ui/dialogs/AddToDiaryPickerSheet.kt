package dev.andre.nutritionist.android.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealType
import dev.andre.nutritionist.presentation.formatters.DateFormatter
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * Шторка выбора даты (включая календарь) и времени приёма пищи перед добавлением блюда/продукта в рацион.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToDiaryPickerSheet(
    itemTitle: String,
    portionSummary: String,
    initialDateEpochMs: Long,
    initialMealType: MealType,
    onConfirm: (dateEpochMs: Long, mealType: MealType) -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val nowMs = remember { Clock.System.now().toEpochMilliseconds() }
    val todayNoonMs = remember(nowMs) {
        DateFormatter.dayRangeEpochMs(nowMs, TimeZone.currentSystemDefault()).first + 12L * 3_600_000L
    }
    val yesterdayNoonMs = remember(todayNoonMs) {
        DateFormatter.shiftDaysEpochMs(todayNoonMs, -1, TimeZone.currentSystemDefault())
    }
    val tomorrowNoonMs = remember(todayNoonMs) {
        DateFormatter.shiftDaysEpochMs(todayNoonMs, 1, TimeZone.currentSystemDefault())
    }
    val startEpochMs = remember(initialDateEpochMs, todayNoonMs) {
        if (initialDateEpochMs > 0L) initialDateEpochMs else todayNoonMs
    }

    var selectedDateEpochMs by remember { mutableLongStateOf(startEpochMs) }
    var selectedMealType by remember { mutableStateOf(initialMealType) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    val selectedDayStart = remember(selectedDateEpochMs) {
        DateFormatter.dayRangeEpochMs(selectedDateEpochMs, TimeZone.currentSystemDefault()).first
    }
    val yesterdayStart = remember(yesterdayNoonMs) {
        DateFormatter.dayRangeEpochMs(yesterdayNoonMs, TimeZone.currentSystemDefault()).first
    }
    val todayStart = remember(todayNoonMs) {
        DateFormatter.dayRangeEpochMs(todayNoonMs, TimeZone.currentSystemDefault()).first
    }
    val tomorrowStart = remember(tomorrowNoonMs) {
        DateFormatter.dayRangeEpochMs(tomorrowNoonMs, TimeZone.currentSystemDefault()).first
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.add_to_diary_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$itemTitle · $portionSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = extendedColors.emeraldAccent,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.add_to_diary_date_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedDayStart == yesterdayStart,
                        onClick = { selectedDateEpochMs = yesterdayNoonMs },
                        label = { Text(stringResource(R.string.add_to_diary_yesterday)) },
                    )
                    FilterChip(
                        selected = selectedDayStart == todayStart,
                        onClick = { selectedDateEpochMs = todayNoonMs },
                        label = { Text(stringResource(R.string.add_to_diary_today)) },
                    )
                    FilterChip(
                        selected = selectedDayStart == tomorrowStart,
                        onClick = { selectedDateEpochMs = tomorrowNoonMs },
                        label = { Text(stringResource(R.string.add_to_diary_tomorrow)) },
                    )
                    val customSelected = selectedDayStart != yesterdayStart &&
                        selectedDayStart != todayStart &&
                        selectedDayStart != tomorrowStart
                    val customLabel = if (customSelected) {
                        DateFormatter.formatDateLabel(selectedDateEpochMs, TimeZone.currentSystemDefault())
                    } else {
                        stringResource(R.string.add_to_diary_pick_date)
                    }
                    FilterChip(
                        selected = customSelected,
                        onClick = { showDatePickerDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = FitIcons.Clock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(customLabel) },
                        modifier = Modifier.testTag("add_to_diary_pick_date_btn"),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.add_to_diary_meal_label),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MealType.entries.forEach { meal ->
                        val labelRes = when (meal) {
                            MealType.BREAKFAST -> R.string.meal_breakfast
                            MealType.LUNCH -> R.string.meal_lunch
                            MealType.DINNER -> R.string.meal_dinner
                            MealType.SNACK -> R.string.meal_snack
                        }
                        FilterChip(
                            selected = selectedMealType == meal,
                            onClick = { selectedMealType = meal },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.testTag("add_to_diary_meal_${meal.name}"),
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = DateFormatter.formatDateLabel(selectedDateEpochMs, TimeZone.currentSystemDefault()),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val mealTitle = stringResource(
                        when (selectedMealType) {
                            MealType.BREAKFAST -> R.string.meal_breakfast
                            MealType.LUNCH -> R.string.meal_lunch
                            MealType.DINNER -> R.string.meal_dinner
                            MealType.SNACK -> R.string.meal_snack
                        },
                    )
                    Text(
                        text = mealTitle,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = extendedColors.emeraldAccent,
                    )
                }
            }

            Button(
                onClick = { onConfirm(selectedDateEpochMs, selectedMealType) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = extendedColors.emeraldAccent,
                    contentColor = Color(0xFF04140C),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("add_to_diary_confirm_btn"),
            ) {
                Text(
                    text = stringResource(R.string.add_to_diary_confirm),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateEpochMs)
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            selectedDateEpochMs = picked + 12L * 3_600_000L
                        }
                        showDatePickerDialog = false
                    },
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
