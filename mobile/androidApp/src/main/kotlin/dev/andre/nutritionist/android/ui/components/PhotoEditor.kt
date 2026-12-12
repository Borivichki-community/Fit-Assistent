package dev.andre.nutritionist.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.andre.nutritionist.domain.model.ImageId
import dev.andre.nutritionist.domain.model.PhotoTarget
import dev.andre.nutritionist.presentation.photo.PhotoEvent
import dev.andre.nutritionist.presentation.photo.PhotoNews
import dev.andre.nutritionist.presentation.photo.PhotoViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

/**
 * Действия с фото карточки на экране деталей. [pick] открывает общую шторку «Добавить фото»: камера, галерея
 * и, когда фото уже есть, «Удалить» — поэтому отдельная кнопка удаления экрану не нужна.
 */
class PhotoEditorActions(
    val isBusy: Boolean,
    val pick: () -> Unit,
    val remove: () -> Unit,
)

/**
 * Подключает редактор фото к экрану карточки.
 *
 * @param onChanged сообщает экрану новый идентификатор фото.
 */
@Composable
fun rememberPhotoEditor(
    target: PhotoTarget?,
    imageId: ImageId?,
    onChanged: (ImageId?) -> Unit,
    onMessage: suspend (String) -> Unit,
    viewModel: PhotoViewModel = koinViewModel(),
): PhotoEditorActions {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnChanged by rememberUpdatedState(onChanged)
    val currentOnMessage by rememberUpdatedState(onMessage)

    LaunchedEffect(viewModel, target, imageId) {
        if (target != null) viewModel.dispatch(PhotoEvent.Ui.Bound(target, imageId))
    }
    LaunchedEffect(viewModel) {
        viewModel.news.collect { news ->
            when (news) {
                is PhotoNews.Changed -> currentOnChanged(news.imageId)
                is PhotoNews.ShowMessage -> launch { currentOnMessage(news.message) }
            }
        }
    }
    val remove = { viewModel.dispatch(PhotoEvent.Ui.RemoveClicked) }
    val pick = rememberPhotoPicker(onRemove = remove.takeIf { imageId != null }) {
        viewModel.dispatch(PhotoEvent.Ui.Picked(it))
    }
    return PhotoEditorActions(
        isBusy = state.isBusy,
        pick = pick,
        remove = remove,
    )
}
