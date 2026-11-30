package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

@Composable
private fun CommunityPlanCard(plan: MealPlanCardUiModel, onEvent: (MealPlansEvent.Ui) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, FitThemeTokens.colors.glassBorderLevel1),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = plan.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = plan.metaLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onEvent(MealPlansEvent.Ui.PlanSelected(plan.id)) }) {
                    Text(stringResource(R.string.plans_open))
                }
                if (plan.canCopy) {
                    Button(onClick = { onEvent(MealPlansEvent.Ui.CopyPlanClicked(plan.id)) }) {
                        Text(stringResource(R.string.plans_copy))
                    }
                }
                if (plan.canSubscribe) {
                    Button(onClick = { onEvent(MealPlansEvent.Ui.SubscribeToPlanClicked(plan.id)) }) {
                        Text(stringResource(R.string.plans_subscribe))
                    }
                }
            }
        }
    }
}
