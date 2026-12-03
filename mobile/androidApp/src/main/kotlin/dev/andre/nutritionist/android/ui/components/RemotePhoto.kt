package dev.andre.nutritionist.android.ui.components

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import dev.andre.nutritionist.android.R
import java.io.File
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

/**
 * Спрашивает, откуда взять фото: камера или галерея. Снимает системное приложение камеры, поэтому разрешения
 * на камеру и галерею не нужны; снимок пишется во временный файл приложения.
 */
@Composable
fun rememberPhotoPicker(onPicked: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnPicked by rememberUpdatedState(onPicked)
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    // Адрес переживает пересоздание экрана, пока открыта камера.
    var shotUri by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { currentOnPicked(it.toString()) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { isTaken ->
        val uri = shotUri
        shotUri = null
        if (isTaken && uri != null) currentOnPicked(uri)
    }
    val noCamera = stringResource(R.string.photo_source_no_camera)

    if (isChoosing) {
        AlertDialog(
            onDismissRequest = { isChoosing = false },
            title = { Text(stringResource(R.string.photo_source_title)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            isChoosing = false
                            val uri = newShotUri(context)
                            shotUri = uri.toString()
                            runCatching { camera.launch(uri) }.onFailure {
                                shotUri = null
                                Toast.makeText(context, noCamera, Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("photo_source_camera"),
                    ) { Text(stringResource(R.string.photo_source_camera)) }
                    TextButton(
                        onClick = {
                            isChoosing = false
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth().testTag("photo_source_gallery"),
                    ) { Text(stringResource(R.string.photo_source_gallery)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { isChoosing = false }) { Text(stringResource(R.string.common_cancel)) }
            },
        )
    }
    return { isChoosing = true }
}

/** Временный файл снимка; прежние снимки не копятся. */
private fun newShotUri(context: Context): Uri {
    val folder = File(context.cacheDir, "camera").apply { mkdirs() }
    folder.listFiles()?.forEach { it.delete() }
    val file = File(folder, "shot-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
