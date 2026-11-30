package dev.andre.nutritionist.android.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight

/** Пометка о значениях, не прошедших проверку. */
@Composable
internal fun NutritionWarning(text: String, modifier: Modifier = Modifier) {
    Text(
        text = "⚠ $text",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.error,
        modifier = modifier.testTag("nutrition_warning"),
    )
}
