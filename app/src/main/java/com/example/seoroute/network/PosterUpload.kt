package com.example.seoroute.network

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

private const val MAX_POSTER_EDGE = 1280

/**
 * Shrinks a picked photo to a JPEG the backend accepts (it caps uploads at 2 MB).
 * ImageDecoder downsamples while decoding and applies the photo's EXIF rotation.
 */
fun compressPoster(context: Context, uri: Uri): ByteArray {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val (width, height) = posterSize(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // hardware bitmaps cannot be re-encoded
    }
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bitmap.recycle()
        out.toByteArray()
    }
}

/** Scales (width, height) so the long edge is at most [MAX_POSTER_EDGE], keeping the aspect ratio. */
internal fun posterSize(width: Int, height: Int): Pair<Int, Int> {
    val scale = minOf(1f, MAX_POSTER_EDGE.toFloat() / maxOf(width, height))
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}
