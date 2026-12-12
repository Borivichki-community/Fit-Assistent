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

class ExerciseDetailViewModel(
    update: ExerciseDetailUpdate,
    commandsFlowHandler: ExerciseDetailCommandsFlowHandler,
    private val uiStateMapper: ExerciseDetailUiStateMapper,
) : ViewModel() {

    private val store: Store<ExerciseDetailState, ExerciseDetailEvent.Ui, ExerciseDetailNews> = KoteaStoreFactory.create(
        initialState = ExerciseDetailState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<ExerciseDetailUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<ExerciseDetailNews> = store.news

    fun dispatch(event: ExerciseDetailEvent.Ui) {
        store.dispatch(event)
    }
}
