package dev.andre.nutritionist.presentation.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class AccountViewModel(
    update: AccountUpdate,
    commandsFlowHandler: AccountCommandsFlowHandler,
    private val uiStateMapper: AccountUiStateMapper,
) : ViewModel() {

    private val store: Store<AccountState, AccountEvent.Ui, AccountNews> = KoteaStoreFactory.create(
        initialState = AccountState(),
        update = update,
        commandsFlowHandler = commandsFlowHandler,
        scope = viewModelScope,
    )

    val state: StateFlow<AccountUiState> = store.state.map(uiStateMapper::map)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), uiStateMapper.map(store.state.value))

    val news: Flow<AccountNews> = store.news

    fun dispatch(event: AccountEvent.Ui) {
        store.dispatch(event)
    }
}
