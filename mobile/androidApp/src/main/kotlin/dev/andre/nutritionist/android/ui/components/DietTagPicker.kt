package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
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
import dev.andre.nutritionist.domain.model.NutritionTag
import dev.andre.nutritionist.presentation.formatters.TagEditorUiModel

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

/** Свои хэштеги и вычисляемые отметки: выбранная отметка остаётся на карточке. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagEditorSection(
    editor: TagEditorUiModel?,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onToggleAuto: (NutritionTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (editor == null) return
    FitSection(title = stringResource(R.string.custom_tags_title), modifier = modifier) {
        Column(
            modifier = Modifier.padding(Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(Spacing.small),
        ) {
            if (editor.custom.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    editor.custom.forEach { tag ->
                        val description = stringResource(R.string.custom_tag_remove, tag)
                        FitChoiceChip(
                            label = "#$tag  ✕",
                            selected = true,
                            onClick = { onRemove(tag) },
                            modifier = Modifier
                                .testTag("custom_tag_$tag")
                                .semantics { contentDescription = description },
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.small),
            ) {
                OutlinedTextField(
                    value = editor.input,
                    onValueChange = onInputChange,
                    label = { Text(stringResource(R.string.custom_tag_input)) },
                    supportingText = { Text(editor.hint) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd() }),
                    modifier = Modifier.weight(1f).testTag("custom_tag_input"),
                )
                TextButton(
                    onClick = onAdd,
                    enabled = editor.canAdd,
                    modifier = Modifier.testTag("custom_tag_add"),
                ) { Text(stringResource(R.string.custom_tag_add)) }
            }
            if (editor.auto.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.auto_tags_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.small),
                    verticalArrangement = Arrangement.spacedBy(Spacing.small),
                ) {
                    editor.auto.forEach { option ->
                        FitChoiceChip(
                            label = option.title,
                            selected = option.isShown,
                            onClick = { onToggleAuto(option.tag) },
                            role = Role.Checkbox,
                            modifier = Modifier.testTag("auto_tag_${option.tag.name}"),
                        )
                    }
                }
            }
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
