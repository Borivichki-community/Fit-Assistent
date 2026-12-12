package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.mealplans.PlanSummaryUiModel

/** Карточка «Сводка рациона на день» по макету экрана планов. */
@Composable
fun PlanSummaryCard(
    summary: PlanSummaryUiModel,
    onAddDishClick: () -> Unit,
    onActivateClick: () -> Unit,
    onActionsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.emeraldAccent
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
        shadowElevation = if (tokens.isDark) 0.dp else 2.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.plans_summary_title),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (summary.canAddDish) {
                        val addDish = stringResource(R.string.plans_add_dish)
                        Surface(
                            onClick = onAddDishClick,
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.5.dp, accent),
                            modifier = Modifier.testTag("plan_add_dish_button").semantics { contentDescription = addDish },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(FitIcons.Plus, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                Text(
                                    text = stringResource(R.string.plans_add_dish_short),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = accent,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Подписи вместо голых значков: молнию путали с генерацией, ползунки — с фильтром.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (summary.canActivate) {
                    LabeledAction(
                        icon = if (summary.isActive) FitIcons.CheckCircle else FitIcons.Calendar,
                        label = stringResource(if (summary.isActive) R.string.plans_in_diary else R.string.plans_to_diary),
                        contentDescription = stringResource(
                            if (summary.isActive) R.string.plans_hide_from_diary else R.string.plans_show_in_diary,
                        ),
                        highlighted = summary.isActive,
                        onClick = onActivateClick,
                        modifier = Modifier.weight(1f).testTag("plan_toggle_diary"),
                    )
                }
                LabeledAction(
                    icon = FitIcons.MoreVertical,
                    label = stringResource(R.string.plans_more_actions),
                    contentDescription = stringResource(R.string.plans_menu),
                    highlighted = false,
                    onClick = onActionsClick,
                    modifier = Modifier.weight(1f).testTag("plan_actions"),
                )
            }

            HorizontalDivider(color = tokens.glassBorderLevel1)

            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryTile(modifier = Modifier.weight(0.8f).fillMaxHeight()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(FitIcons.Flame, null, tint = tokens.activityAccent, modifier = Modifier.size(14.dp))
                        TileLabel(stringResource(R.string.plans_calories))
                    }
                    Text(
                        text = summary.caloriesValue,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    TileLabel(summary.caloriesTargetLabel)
                }
                SummaryTile(modifier = Modifier.weight(1.2f).fillMaxHeight()) {
                    TileLabel(stringResource(R.string.plans_macros))
                    Text(
                        text = summary.macrosLabel,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    MacroBar(
                        shares = listOf(
                            summary.proteinsShare to tokens.infoAccent,
                            summary.fatsShare to tokens.budgetAccent,
                            summary.carbsShare to accent,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(FitIcons.Wallet, null, tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.plans_total_cost, summary.totalCostLabel),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                summary.budgetLabel?.let { budget ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
                    ) {
                        Text(
                            text = budget,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabeledAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.emeraldAccent
    val tint = if (highlighted) accent else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (highlighted) accent.copy(alpha = 0.4f) else tokens.glassBorderLevel1),
        modifier = modifier.heightIn(min = 48.dp).semantics { this.contentDescription = contentDescription },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SummaryTile(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

@Composable
private fun TileLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
}

/** Трёхцветная полоса долей энергии Б/Ж/У; ширина плавно меняется вместе с составом дня. */
@Composable
private fun MacroBar(shares: List<Pair<Float, Color>>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        shares.forEach { (share, color) ->
            val animated by animateFloatAsState(share, tween(durationMillis = 350), label = "macro_share")
            if (animated > 0f) Box(Modifier.weight(animated).fillMaxHeight().background(color))
        }
        val rest = 1f - shares.fold(0f) { acc, pair -> acc + pair.first }
        if (rest > 0.001f) Spacer(Modifier.weight(rest).width(0.dp))
    }
}
