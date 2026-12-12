package dev.andre.nutritionist.android.ui.screens.coaching

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.andre.nutritionist.android.R
import dev.andre.nutritionist.android.ui.components.RemotePhoto
import dev.andre.nutritionist.android.ui.theme.FitThemeTokens
import dev.andre.nutritionist.domain.model.CoverGradient
import dev.andre.nutritionist.presentation.coachcard.CoachCoverUi

/** Фон шапки карточки тренера: готовый градиент или своя картинка (пока она грузится — изумрудный). */
@Composable
fun CoachCoverBackground(cover: CoachCoverUi, modifier: Modifier = Modifier) {
    when (cover) {
        is CoachCoverUi.Gradient -> Box(
            modifier = modifier.background(coverBrush(cover.gradient)).testTag("coach_cover_${cover.gradient.key}"),
        )

        is CoachCoverUi.Picture -> RemotePhoto(
            ref = cover.photo,
            contentDescription = null,
            modifier = modifier.testTag("coach_cover_picture"),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(coverBrush(CoverGradient.EMERALD)))
        }
    }
}

@Composable
fun coverBrush(gradient: CoverGradient): Brush {
    val tokens = FitThemeTokens.colors
    val colors = when (gradient) {
        CoverGradient.EMERALD -> listOf(tokens.emeraldAccent.copy(alpha = 0.55f), tokens.planAccent.copy(alpha = 0.35f))
        CoverGradient.SUNSET -> listOf(Color(0xFFFF9F1C), Color(0xFFFF5470))
        CoverGradient.OCEAN -> listOf(Color(0xFF3D7BFF), Color(0xFF00D1C1))
        CoverGradient.BERRY -> listOf(Color(0xFFB072FF), Color(0xFFFF5FA2))
        CoverGradient.FOREST -> listOf(Color(0xFF1F4D3A), Color(0xFF0E7A55))
    }
    return Brush.linearGradient(colors)
}

@Composable
fun coverName(gradient: CoverGradient): String = stringResource(
    when (gradient) {
        CoverGradient.EMERALD -> R.string.coach_cover_emerald
        CoverGradient.SUNSET -> R.string.coach_cover_sunset
        CoverGradient.OCEAN -> R.string.coach_cover_ocean
        CoverGradient.BERRY -> R.string.coach_cover_berry
        CoverGradient.FOREST -> R.string.coach_cover_forest
    },
)
