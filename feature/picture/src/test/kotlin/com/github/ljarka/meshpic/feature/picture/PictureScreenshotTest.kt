package com.github.ljarka.meshpic.feature.picture

import com.github.ljarka.meshpic.core.codec.PictureCodec
import com.github.ljarka.meshpic.core.codec.PictureId
import com.github.ljarka.meshpic.core.codec.PixelImage
import com.github.ljarka.meshpic.core.testing.appPaparazzi
import com.github.ljarka.meshpic.core.testing.snap
import org.junit.Rule
import org.junit.Test

class PictureScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    /** A made-up landscape: sky, sun, sea, sand. */
    private fun photo(width: Int, height: Int) = PixelImage(
        width,
        height,
        IntArray(width * height) {
            val x = it % width - width * 7 / 10
            val y = it / width
            when {
                x * x + (y - height / 4) * (y - height / 4) < height * height / 90 -> 0xFFFFE070
                y < height / 2 -> 0xFF6FB4E8
                y < height * 7 / 10 -> 0xFF1F5F8B
                else -> 0xFFE2C48D
            }.toInt()
        },
    )

    private fun composed(photo: PixelImage, caption: String, note: CaptionNote? = null): PictureUiState {
        val codec = PictureCodec()
        val packet = codec.encode(photo, caption, PictureId(0, 0, 0))
        val received = checkNotNull(codec.decode(packet))
        return PictureUiState(photo, PicturePreview(received.preview, received.caption, packet.size, note))
    }

    private fun shot(state: PictureUiState, caption: String = "", dark: Boolean = false) = paparazzi.snap(dark = dark) {
        PictureContent("Lake", state, caption, {}, {}, {}, {})
    }

    @Test
    fun choose() = shot(PictureUiState())

    @Test
    fun unreadable() = shot(PictureUiState(isUnreadable = true))

    @Test
    fun ready() = "sunny beach and blue sea".let { shot(composed(photo(400, 300), it), it) }

    @Test
    fun readyDark() = "sunny beach and blue sea".let { shot(composed(photo(400, 300), it), it, dark = true) }

    @Test
    fun tallNotEnglish() = "zolta plaza".let {
        shot(composed(photo(300, 400), it, CaptionNote.NOT_ENGLISH), "żółta plaża")
    }

    @Test
    fun working() = shot(PictureUiState(photo(400, 300)))
}
