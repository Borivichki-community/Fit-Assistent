package dev.andre.nutritionist.android.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.UserId
import dev.andre.nutritionist.presentation.publications.AuthorBadgeEvent
import dev.andre.nutritionist.presentation.publications.AuthorBadgeNews
import dev.andre.nutritionist.presentation.publications.AuthorBadgeUiState
import dev.andre.nutritionist.presentation.publications.AuthorBadgeViewModel
import org.koin.androidx.compose.koinViewModel

/** Значок автора на экране карточки. */
class AuthorBadgeActions(
    val badge: AuthorBadgeUiState.Badge?,
    val open: () -> Unit,
)

/** Подключает значок автора к экрану карточки; для своих и системных карточек [authorId] равен null. */
@Composable
fun rememberAuthorBadge(
    authorId: UserId?,
    onOpenAuthor: (UserId) -> Unit,
    viewModel: AuthorBadgeViewModel = koinViewModel(),
): AuthorBadgeActions {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnOpenAuthor by rememberUpdatedState(onOpenAuthor)

    LaunchedEffect(viewModel, authorId) {
        viewModel.dispatch(AuthorBadgeEvent.Ui.Bound(authorId))
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is AuthorBadgeNews.OpenAuthor -> currentOnOpenAuthor(news.authorId)
            }
        }
    }
    return AuthorBadgeActions(
        badge = state.badge,
        open = { viewModel.dispatch(AuthorBadgeEvent.Ui.Clicked) },
    )
}

/** Круглое фото автора (или первая буква имени), открывающее его профиль. */
@Composable
internal fun AuthorAvatarButton(
    badge: AuthorBadgeUiState.Badge,
    onClick: () -> Unit,
) {
    val accent = FitThemeTokens.colors.emeraldAccent
    val description = stringResource(R.string.detail_author_profile, badge.name)
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .testTag("detail_author")
            .semantics { contentDescription = description },
    ) {
        RemotePhoto(
            ref = badge.avatar,
            contentDescription = null,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .border(1.dp, accent.copy(alpha = 0.4f), CircleShape),
        ) {
            Text(
                text = badge.initial,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
    }
}
