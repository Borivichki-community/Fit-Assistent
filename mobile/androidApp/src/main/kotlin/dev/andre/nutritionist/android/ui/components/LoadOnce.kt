package dev.andre.nutritionist.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModel
import java.util.WeakHashMap

// mutable by design: отметки живут ровно столько, сколько сами ViewModel; читаются и пишутся только на главном потоке.
private val loaded = WeakHashMap<ViewModel, List<Any?>>()

/**
 * Первая загрузка экрана: один раз на жизнь его ViewModel. Поворот и возврат назад её не повторяют, а после
 * выгрузки приложения из памяти ViewModel создаётся заново и экран загружается снова. Отметку нельзя хранить
 * в сохраняемом состоянии экрана: оно переживает выгрузку, и новый пустой ViewModel остался бы без данных.
 */
@Composable
fun LoadOnce(viewModel: ViewModel, vararg keys: Any?, load: () -> Unit) {
    LaunchedEffect(viewModel, *keys) {
        val requested = keys.toList()
        if (loaded[viewModel] != requested) {
            loaded[viewModel] = requested
            load()
        }
    }
}
