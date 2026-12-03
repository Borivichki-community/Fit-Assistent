package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitChoiceChip
import dev.andre.nutritionist.presentation.mealplans.AccessOptionUiModel
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import dev.andre.nutritionist.presentation.mealplans.PlanSheetUiModel
import dev.andre.nutritionist.android.ui.screens.AddMealBottomSheet
import dev.andre.nutritionist.presentation.addmeal.AddMealEvent
import dev.andre.nutritionist.presentation.addmeal.AddMealUiState
import dev.andre.nutritionist.presentation.catalog.CatalogTab
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/** Нижние шторки и диалог подтверждения экрана планов. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanSheets(
    sheet: PlanSheetUiModel,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    val dismiss = { onEvent(MealPlansEvent.Ui.SheetDismissed) }
    if (sheet is PlanSheetUiModel.ConfirmDelete) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.plans_delete_confirm_title)) },
            text = { Text(stringResource(R.string.plans_delete_confirm_text, sheet.title)) },
            confirmButton = {
                TextButton(onClick = { onEvent(MealPlansEvent.Ui.DeleteConfirmed) }) {
                    Text(stringResource(R.string.plans_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = dismiss) { Text(stringResource(R.string.plans_cancel)) }
            },
        )
        return
    }
    if (sheet is PlanSheetUiModel.AddOptions) {
        AddMealBottomSheet(
            uiState = AddMealUiState(mealType = sheet.slot, mealTypeTitle = sheet.title),
            onEvent = { event -> planEvent(event)?.let(onEvent) },
        )
        return
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        when (sheet) {
            is PlanSheetUiModel.Create -> CreatePlanSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.Edit -> EditPlanSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.Menu -> PlanMenuSheet(sheet, onEvent)
            is PlanSheetUiModel.Settings -> PlanSettingsSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.AddDish -> PlanAddDishSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.ApplyDates -> ApplyDatesSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.SharedPlans -> SharedPlansSheet(sheet, isSubmitting, onEvent)
            is PlanSheetUiModel.AddOptions,
            is PlanSheetUiModel.ConfirmDelete,
            -> Unit
        }
    }
}

@Composable
private fun SharedPlansSheet(
    sheet: PlanSheetUiModel.SharedPlans,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    SheetColumn(stringResource(R.string.plans_add_shared)) {
        sheet.plans.forEach { plan ->
            TextButton(
                onClick = { onEvent(MealPlansEvent.Ui.SharedPlanPicked(plan.id)) },
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth().testTag("shared_plan_${plan.id.raw}"),
            ) {
                Text("${plan.title} · ${plan.metaLabel}")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ApplyDatesSheet(
    sheet: PlanSheetUiModel.ApplyDates,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    var showCalendar by remember { mutableStateOf(false) }
    SheetColumn(sheet.title) {
        Text(
            text = sheet.hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sheet.days.forEach { day ->
                FitChoiceChip(
                    label = day.label,
                    selected = day.isSelected,
                    onClick = { onEvent(MealPlansEvent.Ui.ApplyDateToggled(day.date)) },
                    modifier = Modifier.testTag("apply_date_${day.date}"),
                )
            }
        }
        SecondaryAction(
            label = stringResource(R.string.add_to_diary_pick_date),
            onClick = { showCalendar = true },
        )
        PrimaryAction(stringResource(R.string.add_to_diary_confirm), enabled = sheet.canConfirm && !isSubmitting) {
            onEvent(MealPlansEvent.Ui.ApplyDatesConfirmed)
        }
    }
    if (showCalendar) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showCalendar = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onEvent(MealPlansEvent.Ui.ApplyDatePicked(it)) }
                        showCalendar = false
                    },
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showCalendar = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

/** Действия общего окна добавления в терминах плана; генерация по камере и голосом пока закрыта замком. */
private fun planEvent(event: AddMealEvent.Ui): MealPlansEvent.Ui? = when (event) {
    AddMealEvent.Ui.Dismiss -> MealPlansEvent.Ui.SheetDismissed
    AddMealEvent.Ui.OpenCatalogAllClicked -> MealPlansEvent.Ui.AddFromCatalogClicked(CatalogTab.ALL_DISHES)
    AddMealEvent.Ui.SavedFoodClicked -> MealPlansEvent.Ui.AddFromCatalogClicked(CatalogTab.FAVORITES)
    AddMealEvent.Ui.AiGenerateClicked -> MealPlansEvent.Ui.AddWithAiClicked
    is AddMealEvent.Ui.CreateCardClicked -> MealPlansEvent.Ui.CreateCardClicked(event.kind)
    AddMealEvent.Ui.TakePhotoClicked,
    AddMealEvent.Ui.VoiceAssistantClicked,
    is AddMealEvent.Ui.Open,
    -> null
}

@Composable
private fun SheetColumn(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 560.dp)
            .verticalScroll(rememberScrollState())
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}

@Composable
private fun PlanTextFields(
    title: String,
    description: String,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    OutlinedTextField(
        value = title,
        onValueChange = { onEvent(MealPlansEvent.Ui.TitleChanged(it)) },
        label = { Text(stringResource(R.string.plans_name)) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = description,
        onValueChange = { onEvent(MealPlansEvent.Ui.DescriptionChanged(it)) },
        label = { Text(stringResource(R.string.plans_description)) },
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccessFields(
    options: List<AccessOptionUiModel>,
    priceRubInput: String,
    showPrice: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    Text(
        text = stringResource(R.string.plans_access),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FitChoiceChip(
                label = option.label,
                selected = option.isSelected,
                onClick = { onEvent(MealPlansEvent.Ui.AccessModeSelected(option.mode)) },
            )
        }
    }
    if (showPrice) {
        OutlinedTextField(
            value = priceRubInput,
            onValueChange = { onEvent(MealPlansEvent.Ui.PriceRubChanged(it)) },
            label = { Text(stringResource(R.string.plans_price)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PrimaryAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
    ) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SecondaryAction(label: String, onClick: () -> Unit, destructive: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = if (destructive) {
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(label, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CreatePlanSheet(
    sheet: PlanSheetUiModel.Create,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    SheetColumn(stringResource(R.string.plans_create_title)) {
        PlanTextFields(sheet.titleInput, sheet.descriptionInput, onEvent)
        DurationPicker(sheet.durationDays, onEvent)
        AccessFields(sheet.accessOptions, sheet.priceRubInput, sheet.showPrice, onEvent)
        PrimaryAction(stringResource(R.string.plans_create), enabled = !isSubmitting) {
            onEvent(MealPlansEvent.Ui.CreatePlanClicked)
        }
    }
}

/** Длительность рациона от 1 до 30 дней: готовые варианты и точная настройка по дню. */
@Composable
private fun DurationPicker(
    days: Int,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            1 to R.string.plans_duration_day,
            7 to R.string.plans_duration_week,
            14 to R.string.plans_duration_two_weeks,
            30 to R.string.plans_duration_month,
        ).forEach { (preset, label) ->
            FitChoiceChip(
                label = stringResource(label),
                selected = days == preset,
                onClick = { onEvent(MealPlansEvent.Ui.DurationDaysSelected(preset)) },
            )
        }
    }
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.plans_duration_days, days), modifier = Modifier.weight(1f))
        FitChoiceChip(
            label = "−",
            selected = false,
            onClick = { onEvent(MealPlansEvent.Ui.DurationDaysSelected(days - 1)) },
            modifier = Modifier.testTag("plan_duration_minus"),
        )
        FitChoiceChip(
            label = "+",
            selected = false,
            onClick = { onEvent(MealPlansEvent.Ui.DurationDaysSelected(days + 1)) },
            modifier = Modifier.testTag("plan_duration_plus"),
        )
    }
}

@Composable
private fun EditPlanSheet(
    sheet: PlanSheetUiModel.Edit,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    SheetColumn(stringResource(R.string.plans_edit)) {
        PlanTextFields(sheet.titleInput, sheet.descriptionInput, onEvent)
        PrimaryAction(stringResource(R.string.plans_save), enabled = !isSubmitting) {
            onEvent(MealPlansEvent.Ui.EditSaved)
        }
    }
}

@Composable
private fun PlanMenuSheet(sheet: PlanSheetUiModel.Menu, onEvent: (MealPlansEvent.Ui) -> Unit) {
    SheetColumn(sheet.title) {
        if (sheet.canApply) {
            PrimaryAction(stringResource(R.string.plans_apply_dates), enabled = true) {
                onEvent(MealPlansEvent.Ui.ApplyToDatesClicked(sheet.planId))
            }
        }
        if (sheet.canSetActive) {
            SecondaryAction(
                label = stringResource(R.string.plans_set_active),
                onClick = { onEvent(MealPlansEvent.Ui.SetActiveClicked(sheet.planId)) },
            )
        }
        if (sheet.canEdit) {
            SecondaryAction(
                label = stringResource(R.string.plans_access_settings),
                onClick = { onEvent(MealPlansEvent.Ui.SettingsClicked) },
            )
            if (sheet.isPublic) {
                SecondaryAction(
                    label = stringResource(R.string.plans_unpublish),
                    onClick = { onEvent(MealPlansEvent.Ui.UnpublishPlanClicked(sheet.planId)) },
                )
            } else {
                SecondaryAction(
                    label = stringResource(R.string.plans_publish),
                    onClick = { onEvent(MealPlansEvent.Ui.PublishPlanClicked(sheet.planId)) },
                )
            }
            SecondaryAction(
                label = stringResource(R.string.plans_delete),
                destructive = true,
                onClick = { onEvent(MealPlansEvent.Ui.DeleteClicked(sheet.planId)) },
            )
        } else if (sheet.canCopy) {
            PrimaryAction(stringResource(R.string.plans_copy), enabled = true) {
                onEvent(MealPlansEvent.Ui.CopyPlanClicked(sheet.planId))
            }
        } else {
            SecondaryAction(
                label = stringResource(R.string.plans_subscribe),
                onClick = { onEvent(MealPlansEvent.Ui.SubscribeToPlanClicked(sheet.planId)) },
            )
        }
    }
}

@Composable
private fun PlanSettingsSheet(
    sheet: PlanSheetUiModel.Settings,
    isSubmitting: Boolean,
    onEvent: (MealPlansEvent.Ui) -> Unit,
) {
    SheetColumn(stringResource(R.string.plans_settings)) {
        Text(
            text = sheet.statusLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AccessFields(sheet.accessOptions, sheet.priceRubInput, sheet.showPrice, onEvent)
        PrimaryAction(stringResource(R.string.plans_save), enabled = !isSubmitting) {
            onEvent(MealPlansEvent.Ui.SettingsSaved)
        }
        if (sheet.isPublic) {
            SecondaryAction(
                label = stringResource(R.string.plans_unpublish),
                onClick = { onEvent(MealPlansEvent.Ui.UnpublishPlanClicked(sheet.planId)) },
            )
        } else {
            SecondaryAction(
                label = stringResource(R.string.plans_publish),
                onClick = { onEvent(MealPlansEvent.Ui.PublishPlanClicked(sheet.planId)) },
            )
        }
    }
}
