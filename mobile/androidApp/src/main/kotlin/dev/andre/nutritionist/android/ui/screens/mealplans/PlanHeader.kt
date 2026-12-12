package dev.andre.nutritionist.android.ui.screens.mealplans

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import dev.andre.nutritionist.android.ui.dialogs.ShareLinkDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.CircleIconButton
import dev.andre.nutritionist.android.ui.components.FitIcons
import dev.andre.nutritionist.android.ui.components.Spacing
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.presentation.mealplans.PlanHeaderUiModel

/** Шапка экрана: назад, название плана с отметкой «Активен», цель и действия. */
@Composable
fun PlanHeader(
    header: PlanHeaderUiModel,
    /** null — экран открыт вкладкой нижней панели: возвращаться некуда, кнопки «назад» нет. */
    onBackClick: (() -> Unit)?,
    onEditClick: () -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.medium, vertical = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.small),
    ) {
        if (onBackClick != null) {
            CircleIconButton(
                icon = FitIcons.ChevronLeft,
                contentDescription = stringResource(R.string.common_back),
                onClick = onBackClick,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = header.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (header.isActive) {
                    Spacer(Modifier.width(6.dp))
                    ActiveBadge()
                }
            }
            Text(
                text = header.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CircleIconButton(
            icon = FitIcons.Search,
            contentDescription = stringResource(R.string.plans_search_open),
            onClick = onSearchClick,
        )
        header.share?.let { share ->
            var isSharing by remember(share) { mutableStateOf(false) }
            CircleIconButton(
                icon = FitIcons.Share,
                contentDescription = stringResource(R.string.detail_share),
                onClick = { isSharing = true },
                modifier = Modifier.testTag("plan_share"),
            )
            if (isSharing) ShareLinkDialog(share = share, onDismiss = { isSharing = false })
        }
        if (header.canEdit) {
            CircleIconButton(
                icon = FitIcons.Edit,
                contentDescription = stringResource(R.string.plans_edit),
                onClick = onEditClick,
            )
        }
    }
}

@Composable
private fun ActiveBadge() {
    val accent = FitThemeTokens.colors.emeraldAccent
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.size(5.dp).background(accent, CircleShape))
            Text(
                text = stringResource(R.string.plans_active),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                maxLines = 1,
            )
        }
    }
}
