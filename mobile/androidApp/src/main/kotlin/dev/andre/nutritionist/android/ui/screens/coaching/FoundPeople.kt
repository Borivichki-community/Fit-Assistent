package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.model.PersonUiModel

/** Найденные люди: нажатие отправляет приглашение или заявку. */
@Composable
internal fun FoundPeople(people: List<PersonUiModel>, onPick: (UserId) -> Unit) {
    people.forEach { person ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPick(person.userId) }
                .padding(horizontal = Spacing.medium, vertical = 10.dp)
                .testTag("found_person_${person.userId.raw}"),
        ) {
            Text(person.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                person.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
