package dev.andre.nutritionist.presentation.assignedplans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class AssignedPlansViewModel(
    update: AssignedPlansUpdate,
    commandsFlowHandler: AssignedPlansCommandsFlowHandler,
    private val uiStateMapper: AssignedPlansUiStateMapper,
) : ViewModel() {

    private val store: Store<AssignedPlansState, AssignedPlansEvent.Ui, AssignedPlansNews> =
        KoteaStoreFactory.create(
            initialState = AssignedPlansState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<AssignedPlansUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<AssignedPlansNews> = store.news

    fun dispatch(event: AssignedPlansEvent.Ui) {
        store.dispatch(event)
    }
}
