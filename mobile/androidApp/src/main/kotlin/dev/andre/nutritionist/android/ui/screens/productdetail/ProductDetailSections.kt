package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState

@Composable
internal fun PortionStepperCard(
    portionWeightLabel: String,
    portionCaloriesLabel: String,
    portionProteinsLabel: String,
    portionFatsLabel: String,
    portionCarbsLabel: String,
    portionPriceLabel: String?,
    dailyShareLabel: String,
    per100gSummaryLabel: String,
    onDelta: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.detail_portion_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = portionWeightLabel,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("detail_portion_weight"),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StepChip("-50г") { onDelta(-50.0) }
                    StepChip("-10г") { onDelta(-10.0) }
                    StepChip("+10г") { onDelta(10.0) }
                    StepChip("+50г", tag = "detail_portion_plus50") { onDelta(50.0) }
                }
            }

            HorizontalDivider(color = extendedColors.glassBorderLevel1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MacroTile("Ккал", portionCaloriesLabel, extendedColors.emeraldAccent)
                MacroTile("Белки", portionProteinsLabel, MaterialTheme.colorScheme.onSurface)
                MacroTile("Жиры", portionFatsLabel, MaterialTheme.colorScheme.onSurface)
                MacroTile("Углеводы", portionCarbsLabel, MaterialTheme.colorScheme.onSurface)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dailyShareLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = extendedColors.emeraldAccent,
                )
                if (portionPriceLabel != null) {
                    Text(
                        text = portionPriceLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = extendedColors.budgetAccent,
                    )
                }
            }

            Text(
                text = "${stringResource(R.string.detail_per_100g_label)}: $per100gSummaryLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StepChip(
    label: String,
    tag: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun MacroTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ProductEditableFieldsSection(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = uiState.name,
            onValueChange = { onEvent(ProductDetailEvent.Ui.NameChanged(it)) },
            label = { Text(stringResource(R.string.product_detail_name_label)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("product_name_input"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.category,
                onValueChange = { onEvent(ProductDetailEvent.Ui.CategoryChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_category_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.priceInput,
                onValueChange = { onEvent(ProductDetailEvent.Ui.PriceChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_price_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("product_price_input"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedTextField(
                value = uiState.caloriesInput,
                onValueChange = { onEvent(ProductDetailEvent.Ui.CaloriesChanged(it)) },
                label = { Text("Ккал") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("product_cal_input"),
            )
            OutlinedTextField(
                value = uiState.proteinsInput,
                onValueChange = { onEvent(ProductDetailEvent.Ui.ProteinsChanged(it)) },
                label = { Text("Б") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.fatsInput,
                onValueChange = { onEvent(ProductDetailEvent.Ui.FatsChanged(it)) },
                label = { Text("Ж") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.carbsInput,
                onValueChange = { onEvent(ProductDetailEvent.Ui.CarbsChanged(it)) },
                label = { Text("У") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
        }
        OutlinedTextField(
            value = uiState.description,
            onValueChange = { onEvent(ProductDetailEvent.Ui.DescriptionChanged(it)) },
            label = { Text(stringResource(R.string.product_detail_description_label)) },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("product_description_input"),
        )
        OutlinedTextField(
            value = uiState.barcode,
            onValueChange = { onEvent(ProductDetailEvent.Ui.BarcodeChanged(it)) },
            label = { Text(stringResource(R.string.product_detail_barcode_label)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.manufacturer,
                onValueChange = { onEvent(ProductDetailEvent.Ui.ManufacturerChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_manufacturer_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.country,
                onValueChange = { onEvent(ProductDetailEvent.Ui.CountryChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_country_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = uiState.shelfLife,
                onValueChange = { onEvent(ProductDetailEvent.Ui.ShelfLifeChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_shelf_life_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = uiState.storageConditions,
                onValueChange = { onEvent(ProductDetailEvent.Ui.StorageConditionsChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_storage_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun ProductReadOnlyInfoSection(
    uiState: ProductDetailUiState,
) {
    val extendedColors = FitThemeTokens.colors
    val rows = buildList {
        if (uiState.barcode.isNotBlank()) add(stringResource(R.string.product_detail_barcode_label) to uiState.barcode)
        if (uiState.manufacturer.isNotBlank()) add(stringResource(R.string.product_detail_manufacturer_label) to uiState.manufacturer)
        if (uiState.country.isNotBlank()) add(stringResource(R.string.product_detail_country_label) to uiState.country)
        if (uiState.shelfLife.isNotBlank()) add(stringResource(R.string.product_detail_shelf_life_label) to uiState.shelfLife)
        if (uiState.storageConditions.isNotBlank()) add(stringResource(R.string.product_detail_storage_label) to uiState.storageConditions)
    }

    if (uiState.description.isNotBlank() || rows.isNotEmpty()) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.product_detail_info_section),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (uiState.description.isNotBlank()) {
                    Text(
                        text = uiState.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                rows.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
