package dev.andre.nutritionist.presentation.payments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PaymentViewModel(
    update: PaymentUpdate,
    commandsFlowHandler: PaymentCommandsFlowHandler,
    private val uiStateMapper: PaymentUiStateMapper,
) : ViewModel() {

    private val store: Store<PaymentState, PaymentEvent.Ui, PaymentNews> = KoteaStoreFactory.create(
        initialState = PaymentState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<PaymentUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<PaymentNews> = store.news

    fun dispatch(event: PaymentEvent.Ui) {
        store.dispatch(event)
    }
}
