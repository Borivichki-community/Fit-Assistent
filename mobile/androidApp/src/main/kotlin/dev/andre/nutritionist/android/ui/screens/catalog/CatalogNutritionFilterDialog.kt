package dev.andre.nutritionist.android.ui.screens.catalog

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.DietTagPicker
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.catalog.CatalogEvent
import dev.andre.nutritionist.presentation.catalog.CatalogFilterSheet
import dev.andre.nutritionist.presentation.catalog.CatalogMealFilter
import dev.andre.nutritionist.presentation.catalog.CatalogNutritionField

/** Шторка фильтров поиска: вид, чьи блюда, диета и КБЖУ на 100 г; внизу «Сбросить» и «Показать». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogNutritionFilterDialog(
    sheet: CatalogFilterSheet,
    mealFilter: CatalogMealFilter,
    showMealFilter: Boolean,
    onEvent: (CatalogEvent.Ui) -> Unit,
    summaryLabel: String? = null,
    filters: @Composable () -> Unit,
) {
    val editing = sheet as? CatalogFilterSheet.Editing ?: return
    ModalBottomSheet(
        onDismissRequest = { onEvent(CatalogEvent.Ui.CloseFilters) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CatalogFilterSheetContent(editing, mealFilter, showMealFilter, onEvent, summaryLabel, filters)
    }
}

/** Содержимое шторки отдельно от окна: его можно снять снимком и проверить тестом. */
@Composable
internal fun CatalogFilterSheetContent(
    editing: CatalogFilterSheet.Editing,
    mealFilter: CatalogMealFilter,
    showMealFilter: Boolean,
    onEvent: (CatalogEvent.Ui) -> Unit,
    summaryLabel: String?,
    filters: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .testTag("catalog_advanced_filters"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.catalog_filters_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (summaryLabel != null) {
                        Text(
                            text = summaryLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(
                    onClick = { onEvent(CatalogEvent.Ui.CloseFilters) },
                    modifier = Modifier.testTag("catalog_filters_close"),
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = FitIcons.Close,
                            contentDescription = stringResource(R.string.catalog_filters_close),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            filters()
            FilterSectionLabel(stringResource(R.string.catalog_filter_section_diet))
            DietTagPicker(
                options = editing.tagOptions,
                onToggle = { onEvent(CatalogEvent.Ui.DietTagFilterToggled(it)) },
            )
            FilterSectionLabel(stringResource(R.string.catalog_filter_section_macros))
            val rows = listOf(
                MacroRow(R.string.catalog_macro_calories, Color(0xFFFF9F43), CatalogNutritionField.MIN_CALORIES, CatalogNutritionField.MAX_CALORIES),
                MacroRow(R.string.catalog_macro_proteins_g, FitThemeTokens.colors.emeraldAccent, CatalogNutritionField.MIN_PROTEINS, CatalogNutritionField.MAX_PROTEINS),
                MacroRow(R.string.catalog_macro_fats_g, Color(0xFFF5C451), CatalogNutritionField.MIN_FATS, CatalogNutritionField.MAX_FATS),
                MacroRow(R.string.catalog_macro_carbs_g, Color(0xFF5AB0FF), CatalogNutritionField.MIN_CARBS, CatalogNutritionField.MAX_CARBS),
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { row ->
                    MacroRangeRow(
                        label = stringResource(row.label),
                        dot = row.dot,
                        min = editing.values[row.min].orEmpty(),
                        max = editing.values[row.max].orEmpty(),
                        minTag = "catalog_nutrition_${row.min.name}",
                        maxTag = "catalog_nutrition_${row.max.name}",
                        onMin = { onEvent(CatalogEvent.Ui.NutritionInputChanged(row.min, it)) },
                        onMax = { onEvent(CatalogEvent.Ui.NutritionInputChanged(row.max, it)) },
                    )
                }
            }
            if (editing.invalid) {
                Text(
                    text = stringResource(R.string.catalog_filter_invalid),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (showMealFilter) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CatalogMealFilter.entries.forEach { meal ->
                        val label = when (meal) {
                            CatalogMealFilter.ALL -> R.string.catalog_meal_all
                            CatalogMealFilter.BREAKFAST -> R.string.meal_breakfast
                            CatalogMealFilter.LUNCH -> R.string.meal_lunch
                            CatalogMealFilter.DINNER -> R.string.meal_dinner
                            CatalogMealFilter.SNACK -> R.string.meal_snack
                        }
                        FilterChip(
                            selected = mealFilter == meal,
                            onClick = { onEvent(CatalogEvent.Ui.MealFilterSelected(meal)) },
                            label = { Text(stringResource(label)) },
                        )
                    }
                }
            }
            Spacer(Modifier.size(4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { onEvent(CatalogEvent.Ui.ClearNutritionFilters) },
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("catalog_filters_clear"),
            ) {
                Text(stringResource(R.string.catalog_filter_reset), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
            Button(
                onClick = { onEvent(CatalogEvent.Ui.ApplyNutritionFilters) },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FitThemeTokens.colors.emeraldAccent,
                    contentColor = Color(0xFF04140C),
                ),
                modifier = Modifier.weight(2f).heightIn(min = 52.dp).testTag("catalog_filters_apply"),
            ) {
                Text(stringResource(R.string.catalog_filter_show), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

private data class MacroRow(
    val label: Int,
    val dot: Color,
    val min: CatalogNutritionField,
    val max: CatalogNutritionField,
)

@Composable
internal fun FilterSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
        color = FitThemeTokens.colors.emeraldAccent,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun MacroRangeRow(
    label: String,
    dot: Color,
    min: String,
    max: String,
    minTag: String,
    maxTag: String,
    onMin: (String) -> Unit,
    onMax: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            RangeField(min, stringResource(R.string.catalog_filter_min), minTag, onMin)
            RangeField(max, stringResource(R.string.catalog_filter_max), maxTag, onMax)
        }
    }
}

@Composable
private fun RangeField(value: String, hint: String, tag: String, onChange: (String) -> Unit) {
    val accent = FitThemeTokens.colors.emeraldAccent
    val filled = value.isNotBlank()
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = SolidColor(accent),
        modifier = Modifier.width(72.dp).testTag(tag),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .then(
                        if (filled) {
                            Modifier.background(accent.copy(alpha = 0.08f))
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (!filled) {
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                }
                inner()
            }
        },
    )
}
