package com.github.ljarka.meshpic.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.github.ljarka.meshpic.core.ui.theme.QrDark
import com.github.ljarka.meshpic.core.ui.theme.QrLight
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlin.math.ceil

/** [text] as a square QR code with its quiet zone. */
@Composable
fun QrCode(text: String, description: String, modifier: Modifier = Modifier) {
    // Size 0 asks for the smallest matrix: one cell is one module.
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0) }
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = description }) {
        drawRect(QrLight)
        val cell = size.width / matrix.width
        // Rounded up, so no light lines show between modules.
        val module = Size(ceil(cell), ceil(cell))
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) drawRect(QrDark, Offset(x * cell, y * cell), module)
            }
        }
    }
}
