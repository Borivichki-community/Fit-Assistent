package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.domain.model.DietTag
import dev.andre.nutritionist.presentation.formatters.DietTagOption

/** Набор чипов диетических отметок с множественным выбором. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DietTagPicker(
    options: List<DietTagOption>,
    onToggle: (DietTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
        verticalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        options.forEach { option ->
            FitChoiceChip(
                label = option.title,
                selected = option.isSelected,
                onClick = { onToggle(option.tag) },
                role = Role.Checkbox,
                modifier = Modifier.testTag("diet_tag_${option.tag.code}"),
            )
        }
    }
}

/** Секция отметок в редакторе продукта и рецепта. */
@Composable
fun DietTagSection(
    options: List<DietTagOption>,
    onToggle: (DietTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    FitSection(title = stringResource(R.string.diet_tags_title), modifier = modifier) {
        DietTagPicker(options = options, onToggle = onToggle, modifier = Modifier.padding(Spacing.medium))
    }
}
