package dev.andre.nutritionist.android.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.DefaultRegions
import dev.andre.nutritionist.domain.model.Region
import dev.andre.nutritionist.domain.model.RegionId

/**
 * Диалог выбора региона расчёта средних цен продуктов (или средней цены по всем регионам).
 */
@Composable
fun RegionPickerDialog(
    selectedRegionId: RegionId?,
    regions: List<Region> = DefaultRegions.ALL,
    onRegionSelected: (RegionId?) -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                text = stringResource(R.string.profile_region_picker_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RegionOptionRow(
                    title = stringResource(R.string.profile_region_average),
                    selected = selectedRegionId == null,
                    onClick = { onRegionSelected(null) },
                )
                regions.forEach { region ->
                    RegionOptionRow(
                        title = region.name,
                        selected = selectedRegionId == region.id,
                        onClick = { onRegionSelected(region.id) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.common_cancel),
                    color = extendedColors.emeraldAccent,
                )
            }
        },
    )
}

@Composable
private fun RegionOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val extendedColors = FitThemeTokens.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            extendedColors.emeraldAccent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) extendedColors.emeraldAccent.copy(alpha = 0.55f) else extendedColors.glassBorderLevel1,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) extendedColors.emeraldAccent else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = FitIcons.CheckCircle,
                    contentDescription = null,
                    tint = extendedColors.emeraldAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
