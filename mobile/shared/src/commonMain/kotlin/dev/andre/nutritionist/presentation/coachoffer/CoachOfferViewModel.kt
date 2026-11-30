package dev.andre.nutritionist.presentation.coachoffer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class CoachOfferViewModel(
    update: CoachOfferUpdate,
    commandsFlowHandler: CoachOfferCommandsFlowHandler,
    private val uiStateMapper: CoachOfferUiStateMapper,
) : ViewModel() {

    private val store: Store<CoachOfferState, CoachOfferEvent.Ui, CoachOfferNews> = KoteaStoreFactory.create(
        initialState = CoachOfferState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<CoachOfferUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<CoachOfferNews> = store.news

    fun dispatch(event: CoachOfferEvent.Ui) {
        store.dispatch(event)
    }
}
