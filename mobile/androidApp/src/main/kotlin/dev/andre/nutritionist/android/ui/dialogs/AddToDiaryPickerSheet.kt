package dev.andre.nutritionist.android.ui.dialogs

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    onConfirm: (datesEpochMs: List<Long>, mealType: MealType) -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeZone = remember { TimeZone.currentSystemDefault() }
    val today = remember(timeZone) { DateFormatter.dayRangeEpochMs(Clock.System.now().toEpochMilliseconds(), timeZone).first }
    val yesterday = remember(today) { DateFormatter.shiftDaysEpochMs(today, -1, timeZone) }
    val tomorrow = remember(today) { DateFormatter.shiftDaysEpochMs(today, 1, timeZone) }
    val start = remember(initialDateEpochMs, today) {
        if (initialDateEpochMs > 0L) DateFormatter.dayRangeEpochMs(initialDateEpochMs, timeZone).first else today
    }
    var selectedDates by remember(start) { mutableStateOf(setOf(start)) }
    var selectedMealType by remember(initialMealType) { mutableStateOf(initialMealType) }
    var showDatePickerDialog by remember { mutableStateOf(false) }

    fun toggleDate(date: Long) {
        selectedDates = if (date in selectedDates) selectedDates - date else selectedDates + date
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
                    listOf(
                        yesterday to R.string.add_to_diary_yesterday,
                        today to R.string.add_to_diary_today,
                        tomorrow to R.string.add_to_diary_tomorrow,
                    ).forEach { (date, label) ->
                        FilterChip(
                            selected = date in selectedDates,
                            onClick = { toggleDate(date) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                    FilterChip(
                        selected = false,
                        onClick = { showDatePickerDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = FitIcons.Clock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.add_to_diary_pick_date)) },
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

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                selectedDates.sorted().forEach { date ->
                    FilterChip(
                        selected = true,
                        onClick = { toggleDate(date) },
                        label = { Text(DateFormatter.formatDateLabel(date, timeZone)) },
                    )
                }
            }

            Button(
                onClick = { onConfirm(selectedDates.sorted(), selectedMealType) },
                enabled = selectedDates.isNotEmpty(),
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
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { picked ->
                            selectedDates = selectedDates + DateFormatter.utcPickerDayToLocalStart(picked, timeZone)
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
