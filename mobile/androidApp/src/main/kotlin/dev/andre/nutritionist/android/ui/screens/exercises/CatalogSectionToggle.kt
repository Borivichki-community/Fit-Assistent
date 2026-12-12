package dev.andre.nutritionist.android.ui.screens.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.R

/** Заголовок каталога — два раздела: «Блюда» и «Упражнения»; выбранный крупный и яркий. */
@Composable
fun CatalogSectionToggle(
    showExercises: Boolean,
    onSelect: (exercises: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        SectionTitle(stringResource(R.string.catalog_title), !showExercises, "catalog_section_dishes") { onSelect(false) }
        SectionTitle(stringResource(R.string.catalog_exercises_title), showExercises, "catalog_section_exercises") { onSelect(true) }
    }
}

@Composable
private fun SectionTitle(text: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
            fontSize = if (selected) 24.sp else 18.sp,
        ),
        color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(bottom = if (selected) 0.dp else 2.dp)
            .testTag(tag),
    )
}
