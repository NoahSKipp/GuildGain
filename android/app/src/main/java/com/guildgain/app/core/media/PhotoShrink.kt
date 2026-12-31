package com.guildgain.app.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Longest side of an uploaded photo, enough to fill a phone screen. */
const val MAX_PHOTO_SIDE = 1600

private const val MAX_UNTOUCHED_BYTES = 1_000_000
private const val QUALITY = 85
private val ACCEPTED_TYPES = setOf("image/jpeg", "image/png", "image/webp")

class ShrunkPhoto(val bytes: ByteArray, val mimeType: String)

fun scaledSize(width: Int, height: Int): Pair<Int, Int> {
    val longest = max(width, height)
    if (longest <= MAX_PHOTO_SIDE) return width to height
    val scale = MAX_PHOTO_SIDE.toDouble() / longest
    return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
}

fun sampleSizeFor(width: Int, height: Int): Int {
    var sample = 1
    while (max(width, height) / (sample * 2) >= MAX_PHOTO_SIDE) sample *= 2
    return sample
}

fun needsShrink(mimeType: String, byteCount: Int, width: Int, height: Int): Boolean =
    mimeType !in ACCEPTED_TYPES || byteCount > MAX_UNTOUCHED_BYTES || max(width, height) > MAX_PHOTO_SIDE

/** A smaller, upright copy of the picture, or null when the original should be sent. */
fun shrinkPhoto(original: ByteArray, mimeType: String): ShrunkPhoto? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(original, 0, original.size, bounds)
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0 || !needsShrink(mimeType, original.size, width, height)) return null

    val options = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(width, height) }
    val decoded = BitmapFactory.decodeByteArray(original, 0, original.size, options) ?: return null
    val (targetWidth, _) = scaledSize(decoded.width, decoded.height)
    val scale = targetWidth.toFloat() / decoded.width
    // Re-encoding drops the camera's orientation tag, so turn the pixels themselves.
    val matrix = orientationMatrix(original).apply { preScale(scale, scale) }
    val result = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

    // JPEG has no transparency.
    val keepAlpha = mimeType != "image/jpeg" && result.hasAlpha()
    @Suppress("DEPRECATION")
    val format = if (keepAlpha) Bitmap.CompressFormat.WEBP else Bitmap.CompressFormat.JPEG
    val output = ByteArrayOutputStream()
    result.compress(format, QUALITY, output)
    return ShrunkPhoto(output.toByteArray(), if (keepAlpha) "image/webp" else "image/jpeg")
}

private fun orientationMatrix(bytes: ByteArray): Matrix {
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    return Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                postRotate(90f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                postRotate(270f)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
        }
    }
}
