package com.github.ljarka.meshpic.feature.picture

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.meshpic.core.codec.MAX_PICTURE_BYTES
import com.github.ljarka.meshpic.core.codec.PixelImage
import com.github.ljarka.meshpic.core.ui.theme.Dimens

private val PreviewMaxHeight = 360.dp
private val PhotoSize = 72.dp

@Composable
fun PictureScreen(name: String, onBack: () -> Unit, viewModel: PictureViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var caption by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(caption) { viewModel.onCaption(caption) }
    val context = LocalContext.current
    val onPhoto = { uri: String ->
        caption = "" // The old description belongs to the old photo.
        viewModel.onPhoto(uri)
    }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        uri?.let { onPhoto(it.toString()) }
    }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken ->
        if (taken) onPhoto(cameraUri(context).toString())
    }
    var noCamera by remember { mutableStateOf(false) }
    PictureContent(
        name = name,
        state = state,
        caption = caption,
        noCamera = noCamera,
        onCaptionChange = { caption = it },
        onCamera = {
            try {
                camera.launch(cameraUri(context))
            } catch (_: ActivityNotFoundException) {
                noCamera = true
            }
        },
        onGallery = { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        onBack = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureContent(
    name: String,
    state: PictureUiState,
    caption: String,
    onCaptionChange: (String) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    noCamera: Boolean = false,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.picture_title, name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.picture_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(
                padding,
            ).imePadding().verticalScroll(rememberScrollState()).padding(Dimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
        ) {
            if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.isUnreadable) Problem(R.string.picture_unreadable)
            if (noCamera) Problem(R.string.picture_no_camera)
            if (state.photo == null) {
                Choose(enabled = !state.isLoading, onCamera, onGallery)
            } else {
                Prepared(state.photo, state.preview, caption, onCaptionChange, onCamera, onGallery)
            }
        }
    }
}

@Composable
private fun Problem(text: Int) = Text(stringResource(text), color = MaterialTheme.colorScheme.error)

@Composable
private fun ColumnScope.Choose(enabled: Boolean, onCamera: () -> Unit, onGallery: () -> Unit) {
    Text(stringResource(R.string.picture_intro_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.picture_intro_body), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button(onClick = onCamera, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.picture_camera))
    }
    OutlinedButton(onClick = onGallery, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.picture_gallery))
    }
}

@Composable
private fun ColumnScope.Prepared(
    photo: PixelImage,
    preview: PicturePreview?,
    caption: String,
    onCaptionChange: (String) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(R.string.picture_preview_title), style = MaterialTheme.typography.titleMedium)
    val shape = (preview?.image ?: photo).let { it.width.toFloat() / it.height }
    Box(
        Modifier.align(Alignment.CenterHorizontally).heightIn(max = PreviewMaxHeight).aspectRatio(shape),
        contentAlignment = Alignment.Center,
    ) {
        if (preview == null) {
            CircularProgressIndicator()
        } else {
            Image(
                bitmap = rememberBitmap(preview.image),
                contentDescription = stringResource(R.string.picture_preview_description),
                modifier = Modifier.fillMaxSize().clip(MaterialTheme.shapes.large),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
    if (!preview?.caption.isNullOrEmpty()) Text(preview.caption)
    OutlinedTextField(
        value = caption,
        onValueChange = onCaptionChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.picture_caption)) },
        supportingText = {
            Text(
                stringResource(
                    when (preview?.note) {
                        null -> R.string.picture_caption_hint
                        CaptionNote.TOO_LONG -> R.string.picture_caption_too_long
                        CaptionNote.NOT_ENGLISH -> R.string.picture_caption_not_english
                    },
                ),
            )
        },
        isError = preview?.note != null,
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Image(
            bitmap = rememberBitmap(photo),
            contentDescription = stringResource(R.string.picture_original),
            modifier = Modifier.size(PhotoSize).clip(MaterialTheme.shapes.medium),
            contentScale = ContentScale.Crop,
        )
        Column {
            TextButton(onClick = onCamera) { Text(stringResource(R.string.picture_camera_again)) }
            TextButton(onClick = onGallery) { Text(stringResource(R.string.picture_gallery_again)) }
        }
    }
    if (preview != null) {
        Text(stringResource(R.string.picture_size, preview.bytes, MAX_PICTURE_BYTES), color = quiet)
    }
    // Sending is the next step (docs/PLAN.md): it transmits, so it waits for the owner's decision.
    Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.picture_send))
    }
    Text(stringResource(R.string.picture_send_later), color = quiet, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun rememberBitmap(image: PixelImage): ImageBitmap = remember(image) {
    Bitmap.createBitmap(image.pixels, image.width, image.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
