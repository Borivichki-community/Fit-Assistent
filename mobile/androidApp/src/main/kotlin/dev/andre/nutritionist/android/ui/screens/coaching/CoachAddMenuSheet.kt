package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.screens.QuickActionTile
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens

/** Что тренер выбрал в меню «+» у клиента. */
enum class CoachAddChoice { CATALOG, AI, MANUAL, SAVED }

/**
 * Меню добавления блюда клиенту: те же плитки, что в дневнике (каталог, ИИ, своё блюдо, сохранённое).
 * Каждый выбор открывает окно записи клиента, ниже оно ведёт к нужному способу.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachAddMenuSheet(
    title: String,
    onChoice: (CoachAddChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FitThemeTokens.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 28.dp)
                .testTag("coach_add_menu"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            WideAction(
                title = stringResource(R.string.add_meal_open_catalog_title),
                subtitle = stringResource(R.string.add_meal_open_catalog_subtitle),
                isAccent = true,
                onClick = { onChoice(CoachAddChoice.CATALOG) },
                tag = "coach_add_catalog",
            )
            Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionTile(
                    title = stringResource(R.string.add_meal_action_ai),
                    icon = FitIcons.Sparkle,
                    containerBrush = Brush.verticalGradient(
                        listOf(tokens.emeraldAccent.copy(alpha = 0.14f), tokens.emeraldAccent.copy(alpha = 0.05f)),
                    ),
                    borderColor = tokens.emeraldAccent.copy(alpha = 0.30f),
                    iconBoxColor = tokens.emeraldAccent.copy(alpha = 0.16f),
                    iconBoxBorderColor = tokens.emeraldAccent.copy(alpha = 0.30f),
                    iconTint = tokens.emeraldAccent,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    isBold = true,
                    onClick = { onChoice(CoachAddChoice.AI) },
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("coach_add_ai"),
                )
                QuickActionTile(
                    title = stringResource(R.string.coach_add_manual),
                    icon = FitIcons.MealForkKnife,
                    containerBrush = Brush.verticalGradient(
                        listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainerHigh),
                    ),
                    borderColor = tokens.glassBorderLevel1,
                    iconBoxColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    iconBoxBorderColor = tokens.glassBorderLevel1,
                    iconTint = tokens.emeraldAccent,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    isBold = false,
                    onClick = { onChoice(CoachAddChoice.MANUAL) },
                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("coach_add_manual"),
                )
            }
            WideAction(
                title = stringResource(R.string.add_meal_saved_food_title),
                subtitle = stringResource(R.string.client_entry_favorites),
                isAccent = false,
                onClick = { onChoice(CoachAddChoice.SAVED) },
                tag = "coach_add_saved",
            )
        }
    }
}

@Composable
private fun WideAction(title: String, subtitle: String, isAccent: Boolean, onClick: () -> Unit, tag: String) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.emeraldAccent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isAccent) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, if (isAccent) accent.copy(alpha = 0.36f) else tokens.glassBorderLevel1),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = if (isAccent) 0.20f else 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = if (isAccent) 0.32f else 0.24f)),
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isAccent) FitIcons.Search else FitIcons.SavedFoodBox,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
