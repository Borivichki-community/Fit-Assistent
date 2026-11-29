package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.MealPlanTemplateId
import dev.andre.nutritionist.presentation.mealplans.PlanTabUiModel

/** Лента планов: выбранный выделен, свой план можно удалить крестиком, в конце «+ Новый». */
@Composable
fun PlanTabsRow(
    tabs: List<PlanTabUiModel>,
    onSelect: (MealPlanTemplateId) -> Unit,
    onDelete: (MealPlanTemplateId) -> Unit,
    onNewClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.medium, vertical = Spacing.extraSmall),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(tabs, key = { it.id.raw }) { tab ->
            PlanTab(tab = tab, onSelect = { onSelect(tab.id) }, onDelete = { onDelete(tab.id) })
        }
        item(key = "new_plan") { NewPlanTab(onClick = onNewClick) }
    }
}

@Composable
private fun PlanTab(tab: PlanTabUiModel, onSelect: () -> Unit, onDelete: () -> Unit) {
    val tokens = FitThemeTokens.colors
    val dotColor = if (tab.isSelected) tokens.emeraldAccent else tokens.activityAccent
    Surface(
        shape = CircleShape,
        color = if (tab.isSelected) {
            tokens.emeraldAccent.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            1.dp,
            if (tab.isSelected) tokens.emeraldAccent.copy(alpha = 0.55f) else tokens.glassBorderLevel1,
        ),
        modifier = Modifier
            .clip(CircleShape)
            .selectable(selected = tab.isSelected, role = Role.Tab, onClick = onSelect)
            .testTag("plan_tab_${tab.id.raw}"),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(7.dp).background(dotColor, CircleShape))
            Text(
                text = tab.title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (tab.isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
            if (tab.canDelete) {
                val description = stringResource(R.string.plans_delete_tab, tab.title)
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = description, onClick = onDelete)
                        .testTag("delete_plan_${tab.id.raw}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FitIcons.Close,
                        contentDescription = description,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NewPlanTab(onClick: () -> Unit) {
    val accent = FitThemeTokens.colors.emeraldAccent
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.testTag("new_plan_tab"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(FitIcons.Plus, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
            Text(
                text = stringResource(R.string.plans_new),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
            )
        }
    }
}
