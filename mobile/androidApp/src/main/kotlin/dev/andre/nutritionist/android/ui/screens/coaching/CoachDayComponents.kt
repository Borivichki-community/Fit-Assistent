package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.PhotoRef
import dev.andre.nutritionist.presentation.coaching.CoachClientDayUi
import dev.andre.nutritionist.presentation.coaching.MacroMetricUi

/** Круглая фотография клиента с точкой состояния. */
@Composable
internal fun ClientAvatar(
    photo: PhotoRef?,
    isOnline: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val tokens = FitThemeTokens.colors
    Box(modifier = modifier.size(size)) {
        RemotePhoto(
            ref = photo,
            contentDescription = null,
            modifier = Modifier.size(size).clip(CircleShape),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                    Icon(FitIcons.Profile, contentDescription = null, tint = tokens.emeraldAccent)
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = if (isOnline) tokens.emeraldAccent else tokens.sunsetAccent,
            modifier = Modifier.size(size / 4).align(Alignment.BottomEnd),
        ) {}
    }
}

/** «Факт / План»: четыре показателя, полоса калорий, заполненность дневника и расход. */
@Composable
internal fun PlanVersusFact(
    title: String,
    day: CoachClientDayUi,
    modifier: Modifier = Modifier,
) {
    val tokens = FitThemeTokens.colors
    val headlineColor = if (day.isWarning) tokens.sunsetAccent else tokens.emeraldAccent
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = day.headline,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = headlineColor,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            day.metrics.forEach { Metric(it, headlineColor, Modifier.weight(1f)) }
        }
        val progress = day.progress
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                color = headlineColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            )
        }
        Text(
            text = day.diaryLabel,
            style = MaterialTheme.typography.labelMedium,
            color = if (day.hasEntries) tokens.emeraldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = day.spendLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Metric(
    metric: MacroMetricUi,
    highlightColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (metric.isHighlighted) {
            highlightColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = metric.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (metric.isHighlighted) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = metric.value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (metric.isHighlighted) highlightColor else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = metric.target ?: "—",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
