package dev.andre.nutritionist.android.ui.screens.productdetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.productdetail.ProductDetailEvent
import dev.andre.nutritionist.presentation.productdetail.ProductDetailUiState

@Composable
internal fun ProductTitleEditorCard(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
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
            OutlinedTextField(
                value = uiState.category,
                onValueChange = { onEvent(ProductDetailEvent.Ui.CategoryChanged(it)) },
                label = { Text(stringResource(R.string.product_detail_category_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun PortionStepperCard(
    portionWeightLabel: String,
    portionPriceLabel: String?,
    per100gSummaryLabel: String,
    isEditable: Boolean,
    isEditingPrice: Boolean,
    onTogglePriceEdit: () -> Unit,
    onDelta: (Double) -> Unit,
    priceEditorContent: @Composable () -> Unit = {},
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.detail_portion_size_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = portionWeightLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = per100gSummaryLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (portionPriceLabel != null) {
                        Text(
                            text = portionPriceLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = extendedColors.emeraldAccent,
                        )
                    }
                    Surface(
                        onClick = onTogglePriceEdit,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = FitIcons.Edit,
                                contentDescription = null,
                                tint = extendedColors.emeraldAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = stringResource(
                                    if (isEditable && isEditingPrice) R.string.detail_done_mini else R.string.detail_edit_mini,
                                ),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            if (isEditable && isEditingPrice) {
                priceEditorContent()
            }
        }
    }
}

@Composable
internal fun ProductPriceEditorCard(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)
        OutlinedTextField(
            value = uiState.priceInput,
            onValueChange = { onEvent(ProductDetailEvent.Ui.PriceChanged(it)) },
            label = { Text(stringResource(R.string.product_detail_price_label)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("product_price_input"),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.detail_price_unit_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilterChip(
                selected = uiState.priceUnit == "100G",
                onClick = { onEvent(ProductDetailEvent.Ui.PriceUnitChanged("100G")) },
                label = { Text(stringResource(R.string.detail_price_unit_100g)) },
            )
            FilterChip(
                selected = uiState.priceUnit == "KG",
                onClick = { onEvent(ProductDetailEvent.Ui.PriceUnitChanged("KG")) },
                label = { Text(stringResource(R.string.detail_price_unit_kg)) },
            )
            FilterChip(
                selected = uiState.priceUnit == "UNIT",
                onClick = { onEvent(ProductDetailEvent.Ui.PriceUnitChanged("UNIT")) },
                label = { Text(stringResource(R.string.detail_price_unit_unit)) },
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
    val extendedColors = FitThemeTokens.colors
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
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
internal fun ProductNutritionEditorCard(
    uiState: ProductDetailUiState,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extendedColors.emeraldAccent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.detail_per_100g_label),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.caloriesInput,
                    onValueChange = { onEvent(ProductDetailEvent.Ui.CaloriesChanged(it)) },
                    label = { Text("Ккал") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("product_calories_input"),
                )
                OutlinedTextField(
                    value = uiState.proteinsInput,
                    onValueChange = { onEvent(ProductDetailEvent.Ui.ProteinsChanged(it)) },
                    label = { Text("Б") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = uiState.fatsInput,
                    onValueChange = { onEvent(ProductDetailEvent.Ui.FatsChanged(it)) },
                    label = { Text("Ж") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = uiState.carbsInput,
                    onValueChange = { onEvent(ProductDetailEvent.Ui.CarbsChanged(it)) },
                    label = { Text("У") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun ProductDescriptionSection(
    uiState: ProductDetailUiState,
    isEditingMetadata: Boolean,
    onToggleEdit: () -> Unit,
    onEvent: (ProductDetailEvent.Ui) -> Unit,
    onVerifyBarcode: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = FitIcons.Document,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.product_detail_info_section),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Surface(
                onClick = onToggleEdit,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = FitIcons.Edit,
                        contentDescription = null,
                        tint = extendedColors.emeraldAccent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = stringResource(
                            if (isEditingMetadata) R.string.detail_done_mini else R.string.detail_edit_mini,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, extendedColors.glassBorderLevel1),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isEditingMetadata) {
                    OutlinedTextField(
                        value = uiState.description,
                        onValueChange = { onEvent(ProductDetailEvent.Ui.DescriptionChanged(it)) },
                        label = { Text(stringResource(R.string.product_detail_description_label)) },
                        minLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = uiState.barcode,
                        onValueChange = { onEvent(ProductDetailEvent.Ui.BarcodeChanged(it)) },
                        label = { Text(stringResource(R.string.product_detail_barcode_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                } else {
                    Text(
                        text = uiState.description.ifBlank { "Описание не указано" },
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHigh)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        InfoCell(
                            label = stringResource(R.string.product_detail_manufacturer_label),
                            value = uiState.manufacturer.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                        )
                        InfoCell(
                            label = stringResource(R.string.product_detail_country_label),
                            value = uiState.country.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        InfoCell(
                            label = stringResource(R.string.product_detail_shelf_life_label),
                            value = uiState.shelfLife.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                        )
                        InfoCell(
                            label = stringResource(R.string.product_detail_storage_label),
                            value = uiState.storageConditions.ifBlank { "—" },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = FitIcons.Barcode,
                                    contentDescription = null,
                                    tint = extendedColors.emeraldAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${stringResource(R.string.product_detail_barcode_label)}: ${uiState.barcode.ifBlank { "—" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            TextButton(onClick = onVerifyBarcode) {
                                Text(
                                    text = stringResource(R.string.detail_verify_barcode),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = extendedColors.emeraldAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
