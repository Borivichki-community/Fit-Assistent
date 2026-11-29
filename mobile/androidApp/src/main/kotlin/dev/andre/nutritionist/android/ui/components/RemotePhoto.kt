package dev.andre.nutritionist.android.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import dev.andre.nutritionist.android.media.LocalPhotoLoader
import dev.andre.nutritionist.domain.model.PhotoRef

/** Фото с сервера; пока его нет или оно не задано, показывается [placeholder]. */
@Composable
fun RemotePhoto(
    ref: PhotoRef?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit,
) {
    val loader = LocalPhotoLoader.current
    val image by produceState(initialValue = ref?.let(loader::cached), ref, loader) {
        value = ref?.let(loader::cached)
        if (ref != null && value == null) value = loader.load(ref)
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val shown = image
        if (shown != null) {
            Image(
                bitmap = shown,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().testTag("remote_photo"),
            )
        } else {
            placeholder()
        }
    }
}

/** Открывает системный выбор фото; разрешения на доступ к галерее не нужны. */
@Composable
fun rememberPhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onPicked(it.toString()) }
    }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
