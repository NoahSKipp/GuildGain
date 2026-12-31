package com.guildgain.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_DECODE_SIDE = 2048
private const val OUTPUT_SIDE = 512

private fun decodeBitmap(context: android.content.Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = max(info.size.width, info.size.height)
            if (side > MAX_DECODE_SIDE) {
                decoder.setTargetSampleSize(((side + MAX_DECODE_SIDE - 1) / MAX_DECODE_SIDE).coerceAtLeast(2))
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_DECODE_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}.getOrNull()

/**
 * Full-screen square cropper: drag to move, pinch to zoom. Returns a 512x512 JPEG in the app cache.
 */
@Composable
fun ImageCropDialog(
    uri: Uri,
    onCancel: () -> Unit,
    onCropped: (Uri) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var zoom by remember(uri) { mutableStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var viewport by remember(uri) { mutableStateOf(0f) }
    var saving by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        val decoded = withContext(Dispatchers.IO) { decodeBitmap(context, uri) }
        if (decoded == null) failed = true else bitmap = decoded
    }

    fun baseScale(b: Bitmap, v: Float): Float = max(v / b.width, v / b.height)

    fun clamp(b: Bitmap, v: Float, z: Float, o: Offset): Offset {
        val s = baseScale(b, v) * z
        val maxX = ((b.width * s) - v).coerceAtLeast(0f) / 2f
        val maxY = ((b.height * s) - v).coerceAtLeast(0f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "Move and zoom your photo",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(Color(0xFF111111)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .pointerInput(bmp) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val v = size.width.toFloat()
                                    viewport = v
                                    val newZoom = (zoom * gestureZoom).coerceIn(1f, 6f)
                                    zoom = newZoom
                                    offset = clamp(bmp, v, newZoom, offset + pan)
                                }
                            },
                    ) {
                        viewport = size.width
                        val s = baseScale(bmp, size.width) * zoom
                        val o = clamp(bmp, size.width, zoom, offset)
                        val w = (bmp.width * s).roundToInt()
                        val h = (bmp.height * s).roundToInt()
                        val left = (size.width / 2f + o.x - w / 2f).roundToInt()
                        val top = (size.height / 2f + o.y - h / 2f).roundToInt()
                        drawImage(
                            image = bmp.asImageBitmap(),
                            dstOffset = IntOffset(left, top),
                            dstSize = IntSize(w, h),
                        )
                        // Circle guide: avatars are shown round.
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = size.width / 2f - 2f,
                            style = Stroke(width = 3f),
                        )
                        drawRect(
                            color = Color.White.copy(alpha = 0.35f),
                            topLeft = Offset.Zero,
                            size = Size(size.width, size.height),
                            style = Stroke(width = 2f),
                        )
                    }
                } else {
                    Text(
                        if (failed) "Couldn't open this image" else "Loading…",
                        color = Color.White,
                    )
                }
            }
            Text(
                "Pinch to zoom, drag to reposition. The circle shows what others will see.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = onCancel, modifier = Modifier.weight(1f), enabled = !saving) {
                    Text("Cancel")
                }
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        val b = bitmap ?: return@Button
                        val v = viewport.takeIf { it > 0f } ?: return@Button
                        saving = true
                        val o = clamp(b, v, zoom, offset)
                        val s = baseScale(b, v) * zoom
                        val srcSide = (v / s).coerceAtMost(minOf(b.width, b.height).toFloat())
                        val srcLeft = ((b.width * s / 2f - v / 2f - o.x) / s).coerceIn(0f, b.width - srcSide)
                        val srcTop = ((b.height * s / 2f - v / 2f - o.y) / s).coerceIn(0f, b.height - srcSide)
                        scope.launch {
                            val file = withContext(Dispatchers.IO) {
                                val cropped = Bitmap.createBitmap(
                                    b,
                                    srcLeft.roundToInt(),
                                    srcTop.roundToInt(),
                                    srcSide.roundToInt().coerceAtLeast(1),
                                    srcSide.roundToInt().coerceAtLeast(1),
                                )
                                val scaled = Bitmap.createScaledBitmap(cropped, OUTPUT_SIDE, OUTPUT_SIDE, true)
                                val file = File(context.cacheDir, "crop_${System.currentTimeMillis()}.jpg")
                                file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                                file
                            }
                            onCropped(Uri.fromFile(file))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = bitmap != null && !saving,
                ) {
                    Text("Use photo")
                }
            }
        }
    }
}
