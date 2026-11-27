package dev.andre.nutritionist.presentation.productdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProductDetailViewModel(
    update: ProductDetailUpdate,
    commandsFlowHandler: ProductDetailCommandsFlowHandler,
    private val uiStateMapper: ProductDetailUiStateMapper,
) : ViewModel() {

    private val store: Store<ProductDetailState, ProductDetailEvent.Ui, ProductDetailNews> =
        KoteaStoreFactory.create(
            initialState = ProductDetailState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<ProductDetailUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<ProductDetailNews> = store.news

    fun dispatch(event: ProductDetailEvent.Ui) {
        store.dispatch(event)
    }
}
