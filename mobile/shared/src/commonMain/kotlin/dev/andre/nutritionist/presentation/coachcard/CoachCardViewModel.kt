package dev.andre.nutritionist.presentation.coachcard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CoachCardViewModel(
    update: CoachCardUpdate,
    commandsFlowHandler: CoachCardCommandsFlowHandler,
    private val uiStateMapper: CoachCardUiStateMapper,
) : ViewModel() {

    private val store: Store<CoachCardState, CoachCardEvent.Ui, CoachCardNews> = KoteaStoreFactory.create(
        initialState = CoachCardState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<CoachCardUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<CoachCardNews> = store.news

    fun dispatch(event: CoachCardEvent.Ui) {
        store.dispatch(event)
    }
}
