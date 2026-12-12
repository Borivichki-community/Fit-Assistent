package dev.andre.nutritionist.presentation.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ExerciseCatalogViewModel(
    update: ExerciseCatalogUpdate,
    commandsFlowHandler: ExerciseCatalogCommandsFlowHandler,
    private val uiStateMapper: ExerciseCatalogUiStateMapper,
) : ViewModel() {

    private val store: Store<ExerciseCatalogState, ExerciseCatalogEvent.Ui, ExerciseCatalogNews> = KoteaStoreFactory.create(
        initialState = ExerciseCatalogState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ExerciseCatalogUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<ExerciseCatalogNews> = store.news

    fun dispatch(event: ExerciseCatalogEvent.Ui) {
        store.dispatch(event)
    }
}
