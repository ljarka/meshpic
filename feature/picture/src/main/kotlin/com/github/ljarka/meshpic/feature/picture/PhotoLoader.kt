package com.github.ljarka.meshpic.feature.picture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.github.ljarka.meshpic.core.codec.PixelImage
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads a photo the person chose, upright and scaled down. Null when it can't be read. */
interface PhotoLoader {
    suspend fun load(uri: String): PixelImage?
}

class CameraFileProvider : FileProvider()

private const val LONG_SIDE = 1024

/** Where the camera app writes the photo; there is at most one, removed as soon as it is loaded. */
internal fun cameraUri(context: Context): Uri {
    val file = File(context.cacheDir, "camera/photo.jpg")
    file.parentFile?.mkdirs()
    return FileProvider.getUriForFile(context, "${context.packageName}.camera", file)
}

internal class AndroidPhotoLoader @Inject constructor(@param:ApplicationContext private val context: Context) :
    PhotoLoader {
    override suspend fun load(uri: String): PixelImage? = withContext(Dispatchers.IO) {
        val source = Uri.parse(uri)
        // Broken files, a revoked permission or a photo too big for the memory: the person just picks another one.
        val image = runCatching { read(source) }.getOrNull()
        if (source == cameraUri(context)) context.contentResolver.delete(source, null, null)
        image
    }

    private fun read(uri: Uri): PixelImage? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri) { BitmapFactory.decodeStream(it, null, bounds) }
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        if (longSide <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize =
                maxOf(1, Integer.highestOneBit(longSide / LONG_SIDE))
        }
        val bitmap = open(uri) { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val turned = turn(bitmap, runCatching { open(uri) { ExifInterface(it).orientation() } }.getOrNull())
        val pixels = IntArray(turned.width * turned.height)
        turned.getPixels(pixels, 0, turned.width, 0, 0, turned.width, turned.height)
        return PixelImage(turned.width, turned.height, pixels)
    }

    private fun <T> open(uri: Uri, read: (InputStream) -> T): T? =
        context.contentResolver.openInputStream(uri)?.use(read)

    private fun ExifInterface.orientation() =
        getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)

    private fun turn(bitmap: Bitmap, orientation: Int?): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)

            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)

            ExifInterface.ORIENTATION_TRANSPOSE -> matrix.apply {
                setRotate(90f)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)

            ExifInterface.ORIENTATION_TRANSVERSE -> matrix.apply {
                setRotate(-90f)
                postScale(-1f, 1f)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)

            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}

@Module
@InstallIn(ViewModelComponent::class)
internal interface PictureModule {
    @Binds
    fun photoLoader(loader: AndroidPhotoLoader): PhotoLoader
}
