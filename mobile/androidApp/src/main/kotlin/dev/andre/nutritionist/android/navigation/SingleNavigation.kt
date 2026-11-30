package dev.andre.nutritionist.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import androidx.navigation.NavOptionsBuilder

private const val OPENED_ROUTE = "opened_route"
private const val DIALOG_NAVIGATOR = "dialog"

private val String.screenName: String
    get() = substringBefore('/').substringBefore('?')

/**
 * Открывает экран один раз: нажатия, накопившиеся, пока приложение было занято, не плодят копии экрана.
 * Пока переход не закончился, верхний экран ещё не в состоянии RESUMED; после перехода повтор того же
 * маршрута узнаётся по отметке на открытом экране. Таймеры не нужны: сколько бы ни длилась задержка,
 * лишний переход не пройдёт.
 *
 * Только для переходов по действию пользователя: служебные перенаправления (вход, выход, ссылка,
 * уведомление) должны проходить всегда и вызывают [NavController.navigate].
 */
fun NavController.navigateOnce(route: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    val current = currentBackStackEntry
    if (current != null) {
        if (!current.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        // Окно готово сразу после открытия, а в адрес генератора входит текущее время, поэтому
        // повтор окна узнаётся по виду экрана.
        val isSameDialog = current.destination.navigatorName == DIALOG_NAVIGATOR &&
            current.destination.route?.screenName == route.screenName
        if (isSameDialog || current.savedStateHandle.get<String>(OPENED_ROUTE) == route) return
    }
    navigate(route, builder)
    currentBackStackEntry?.savedStateHandle?.set(OPENED_ROUTE, route)
}

/**
 * «Назад» экрана: закрывает только тот экран, на котором создано. Нажатия, накопившиеся за время
 * задержки, видят наверху уже другой экран и ничего не делают.
 */
@Composable
fun NavController.rememberBack(): () -> Unit {
    val screen = LocalLifecycleOwner.current
    return remember(this, screen) {
        { if (currentBackStackEntry === screen) popBackStack() }
    }
}
