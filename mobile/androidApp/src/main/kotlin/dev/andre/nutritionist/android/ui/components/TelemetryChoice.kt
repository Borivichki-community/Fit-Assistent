package dev.andre.nutritionist.android.ui.components

import androidx.compose.runtime.compositionLocalOf

/** Выбор об отправке статистики: переключатель стоит рядом с согласием, отдельное окно не нужно. */
class TelemetryChoice(val allowed: Boolean, val onChange: (Boolean) -> Unit)

/** `null`, когда сбор статистики в сборке не настроен: тогда переключателя нет. */
val LocalTelemetryChoice = compositionLocalOf<TelemetryChoice?> { null }
