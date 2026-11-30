package dev.andre.nutritionist.android.ui.screens.daynote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.daynote.CoachNoteUi

/** Что тренеры сказали о выбранном дне; без замечаний ничего не занимает. */
@Composable
fun CoachNoteCards(notes: List<CoachNoteUi>, modifier: Modifier = Modifier) {
    if (notes.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        notes.forEach { note ->
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(Spacing.medium).testTag("coach_note_${note.key}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(note.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    if (note.isApproved) {
                        Text(
                            stringResource(R.string.coach_day_approved),
                            style = MaterialTheme.typography.labelLarge,
                            color = FitThemeTokens.colors.emeraldAccent,
                        )
                    }
                    note.comment?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
