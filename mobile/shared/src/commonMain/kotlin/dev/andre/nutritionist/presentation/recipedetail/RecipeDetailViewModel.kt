package dev.andre.nutritionist.presentation.recipedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class RecipeDetailViewModel(
    update: RecipeDetailUpdate,
    commandsFlowHandler: RecipeDetailCommandsFlowHandler,
    private val uiStateMapper: RecipeDetailUiStateMapper,
) : ViewModel() {

    private val store: Store<RecipeDetailState, RecipeDetailEvent.Ui, RecipeDetailNews> =
        KoteaStoreFactory.create(
            initialState = RecipeDetailState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<RecipeDetailUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<RecipeDetailNews> = store.news

    fun dispatch(event: RecipeDetailEvent.Ui) {
        store.dispatch(event)
    }
}
