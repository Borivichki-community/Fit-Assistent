package dev.andre.nutritionist.presentation.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.andre.nutritionist.core.kotea.KoteaStoreFactory
import dev.andre.nutritionist.core.kotea.Store
import dev.andre.nutritionist.core.kotea.UiStateMapper
import dev.andre.nutritionist.domain.model.PhotoRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PhotoUiStateMapper : UiStateMapper<PhotoState, PhotoUiState> {
    override fun map(state: PhotoState): PhotoUiState {
        val target = state.target
        val imageId = state.currentImageId
        val isBusy = state.content !is PhotoState.Content.Ready
        return PhotoUiState(
            photo = if (target != null && imageId != null) PhotoRef(target.kind, imageId) else null,
            canEdit = target != null,
            canRemove = imageId != null && !isBusy,
            isBusy = isBusy,
        )
    }
}

class PhotoViewModel(
    update: PhotoUpdate,
    commandsFlowHandler: PhotoCommandsFlowHandler,
    private val uiStateMapper: PhotoUiStateMapper,
) : ViewModel() {

    private val store: Store<PhotoState, PhotoEvent.Ui, PhotoNews> =
        KoteaStoreFactory.create(
            initialState = PhotoState(),
            update = update,
            commandsFlowHandler = commandsFlowHandler,
            scope = viewModelScope,
        )

    val state: StateFlow<PhotoUiState> =
        store.state
            .map(uiStateMapper::map)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000L),
                initialValue = uiStateMapper.map(store.state.value),
            )

    val news: Flow<PhotoNews> = store.news

    fun dispatch(event: PhotoEvent.Ui) {
        store.dispatch(event)
    }
}
