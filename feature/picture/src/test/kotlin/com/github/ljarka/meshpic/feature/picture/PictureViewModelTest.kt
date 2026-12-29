package com.github.ljarka.meshpic.feature.picture

import com.github.ljarka.meshpic.core.codec.MAX_PICTURE_BYTES
import com.github.ljarka.meshpic.core.codec.PixelImage
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PictureViewModelTest {
    private val red = PixelImage(40, 30, IntArray(1200) { 0xFFC02020.toInt() })
    private val blue = PixelImage(30, 40, IntArray(1200) { 0xFF2020C0.toInt() })

    // Created inside the test: its scope needs the test's main dispatcher.
    private val viewModel by lazy {
        PictureViewModel(
            object : PhotoLoader {
                override suspend fun load(uri: String) = mapOf("red" to red, "blue" to blue)[uri]
            },
        )
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun previewWhere(condition: (PicturePreview) -> Boolean): PicturePreview =
        checkNotNull(viewModel.uiState.first { state -> state.preview?.let(condition) == true }.preview)

    @Test
    fun `shows what the other person would get`() = runTest(timeout = 10.seconds) {
        viewModel.onPhoto("red")
        viewModel.onCaption("Brown dog, sunny beach!")
        val preview = previewWhere { it.caption.isNotEmpty() }
        assertEquals("brown dog, sunny beach", preview.caption)
        assertNull(preview.note)
        assertTrue(preview.bytes in 13..MAX_PICTURE_BYTES)
        assertEquals(4f / 3, preview.image.width.toFloat() / preview.image.height, 0.01f)
    }

    @Test
    fun `tells when words are lost`() = runTest(timeout = 10.seconds) {
        viewModel.onPhoto("red")
        viewModel.onCaption("xylophone quartz zeppelin ".repeat(20))
        assertEquals(CaptionNote.TOO_LONG, previewWhere { it.note != null }.note)
        viewModel.onCaption("żółty pies")
        assertEquals(CaptionNote.NOT_ENGLISH, previewWhere { it.note != CaptionNote.TOO_LONG && it.note != null }.note)
    }

    @Test
    fun `a new photo never shows the old preview`() = runTest(timeout = 10.seconds) {
        viewModel.onPhoto("red")
        previewWhere { true }
        viewModel.onPhoto("blue")
        val state = viewModel.uiState.first { it.photo === blue && it.preview != null }
        assertTrue(checkNotNull(state.preview).image.let { it.height > it.width })
    }

    @Test
    fun `an unreadable photo keeps the previous one`() = runTest(timeout = 10.seconds) {
        viewModel.onPhoto("red")
        viewModel.onPhoto("broken")
        val state = viewModel.uiState.first { it.isUnreadable }
        assertSame(red, state.photo)
    }
}
