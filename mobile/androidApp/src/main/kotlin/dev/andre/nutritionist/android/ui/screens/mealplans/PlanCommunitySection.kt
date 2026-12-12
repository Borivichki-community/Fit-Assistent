package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.mealplans.MealPlanCardUiModel
import dev.andre.nutritionist.presentation.mealplans.MealPlansEvent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.testTag

/** Поиск планов: свои и открытые планы других пользователей. */
@Composable
fun PlanSearchPanel(
    query: String,
    plans: List<MealPlanCardUiModel>,
    onEvent: (MealPlansEvent.Ui) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.plans_community),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { onEvent(MealPlansEvent.Ui.SearchQueryChanged(it)) },
            placeholder = { Text(stringResource(R.string.plans_search)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onEvent(MealPlansEvent.Ui.SearchClicked) }),
            trailingIcon = {
                IconButton(onClick = { onEvent(MealPlansEvent.Ui.SearchClicked) }) {
                    Icon(FitIcons.Search, contentDescription = stringResource(R.string.plans_find))
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("plan_search_field"),
        )
        if (plans.isEmpty()) {
            Text(
                text = stringResource(R.string.plans_community_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        plans.forEach { plan -> CommunityPlanCard(plan, onEvent) }
    }
}

/** Вся карточка открывает план; единственная кнопка справа — «Добавить к себе». */
@Composable
private fun CommunityPlanCard(plan: MealPlanCardUiModel, onEvent: (MealPlansEvent.Ui) -> Unit) {
    val tokens = FitThemeTokens.colors
    val accent = tokens.emeraldAccent
    Surface(
        onClick = { onEvent(MealPlansEvent.Ui.PlanSelected(plan.id)) },
        modifier = Modifier.fillMaxWidth().testTag("community_plan_${plan.id.raw}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, tokens.glassBorderLevel1),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = plan.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (plan.isWorkout) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(tokens.activityAccent))
                    }
                    Text(
                        text = plan.metaLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                plan.canCopy -> Surface(
                    onClick = { onEvent(MealPlansEvent.Ui.CopyPlanClicked(plan.id)) },
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                    modifier = Modifier.size(48.dp).testTag("community_plan_add_${plan.id.raw}"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = FitIcons.Plus,
                            contentDescription = stringResource(R.string.plans_copy),
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                plan.canSubscribe -> TextButton(onClick = { onEvent(MealPlansEvent.Ui.SubscribeToPlanClicked(plan.id)) }) {
                    Text(stringResource(R.string.plans_subscribe))
                }
                else -> Icon(
                    imageVector = FitIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp).size(18.dp),
                )
            }
        }
    }
}
