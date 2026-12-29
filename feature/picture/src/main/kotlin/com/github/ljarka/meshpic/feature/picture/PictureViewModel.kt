package com.github.ljarka.meshpic.feature.picture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.meshpic.core.codec.PictureCodec
import com.github.ljarka.meshpic.core.codec.PictureId
import com.github.ljarka.meshpic.core.codec.PixelImage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CaptionNote {
    /** Some words don't fit. */
    TOO_LONG,

    /** Letters outside the English alphabet are lost. */
    NOT_ENGLISH,
}

/** What the other person would get. */
class PicturePreview(val image: PixelImage, val caption: String, val bytes: Int, val note: CaptionNote?)

data class PictureUiState(
    val photo: PixelImage? = null,
    /** Null while it is being worked out. */
    val preview: PicturePreview? = null,
    val isLoading: Boolean = false,
    val isUnreadable: Boolean = false,
)

private const val TYPING_PAUSE_MS = 300L
private const val STOP_AFTER_MS = 5_000L

@HiltViewModel
class PictureViewModel @Inject constructor(private val loader: PhotoLoader) : ViewModel() {
    private val codec = PictureCodec()
    private val chosen = MutableStateFlow(PictureUiState())
    private val caption = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val preview = combine(chosen, caption) { state, text -> state.photo to text }
        .mapLatest { (photo, text) ->
            photo?.let {
                delay(TYPING_PAUSE_MS)
                it to withContext(Dispatchers.Default) { pack(it, text) }
            }
        }

    // Kept with its photo, so that a new photo never shows the old one's preview.
    val uiState: StateFlow<PictureUiState> = combine(chosen, preview.onStart { emit(null) }) { state, made ->
        state.copy(preview = made?.takeIf { it.first === state.photo }?.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), PictureUiState())

    fun onPhoto(uri: String) {
        chosen.update { it.copy(isLoading = true, isUnreadable = false) }
        viewModelScope.launch {
            val photo = loader.load(uri)
            chosen.update { PictureUiState(photo ?: it.photo, isUnreadable = photo == null) }
        }
    }

    fun onCaption(text: String) {
        caption.value = text
    }

    private fun pack(photo: PixelImage, text: String): PicturePreview {
        val packet = codec.encode(photo, text, PictureId(sender = 0, number = 0, minutes = 0))
        val received = checkNotNull(codec.decode(packet))
        val note = when {
            text.any { it.isLetter() && it.lowercaseChar() !in 'a'..'z' } -> CaptionNote.NOT_ENGLISH
            received.caption != codec.readable(text) -> CaptionNote.TOO_LONG
            else -> null
        }
        return PicturePreview(received.preview, received.caption, packet.size, note)
    }
}
