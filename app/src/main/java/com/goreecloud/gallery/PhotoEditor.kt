package com.goreecloud.gallery

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import androidx.core.net.toUri
import androidx.core.graphics.createBitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.roundToInt

enum class CropRatio(val label: String, val w: Int, val h: Int) {
    Original("Original", 0, 0), Square("1:1", 1, 1), Landscape("4:3", 4, 3),
    Portrait("3:4", 3, 4), Wide("16:9", 16, 9), Freeform("Freeform", 0, 0)
}
data class EditSpec(val quarterTurns: Int = 0, val mirror: Boolean = false, val square: Boolean = false,
    val ratio: CropRatio = CropRatio.Original, val brightness: Int = 0, val contrast: Int = 0, val saturation: Int = 0, val freeform: FreeformCrop = FreeformCrop(), val warmth: Int = 0) {
    init { require(brightness in -100..100 && contrast in -100..100 && saturation in -100..100 && warmth in -100..100) }
    val cropRatio get() = if (square) CropRatio.Square else ratio
    val adjusted get() = brightness != 0 || contrast != 0 || saturation != 0 || warmth != 0
    fun rotate() = copy(quarterTurns = (quarterTurns + 1) % 4, freeform = FreeformCrop())
    fun flip() = copy(mirror = !mirror, freeform = FreeformCrop())
    fun crop() = copy(square = !square, ratio = CropRatio.Original)
}
data class CropBounds(val x: Int, val y: Int, val width: Int, val height: Int)
fun centeredCrop(width: Int, height: Int, square: Boolean): CropBounds {
    require(width > 0 && height > 0)
    val edge = minOf(width, height)
    return if (square) CropBounds((width-edge)/2, (height-edge)/2, edge, edge)
    else CropBounds(0, 0, width, height)
}
fun aspectCrop(width: Int, height: Int, ratio: CropRatio): CropBounds {
    require(width > 0 && height > 0)
    if (ratio == CropRatio.Original || ratio == CropRatio.Freeform) return CropBounds(0,0,width,height)
    val w: Int
    val h: Int
    if (width.toLong() * ratio.h > height.toLong() * ratio.w) {
        h = height
        w = maxOf(1, (height.toLong() * ratio.w / ratio.h).toInt())
    } else {
        w = width
        h = maxOf(1, (width.toLong() * ratio.h / ratio.w).toInt())
    }
    return CropBounds((width-w)/2,(height-h)/2,w,h)
}
// Contrast around mid-gray; brightness is an additive offset. Alpha is unchanged.
fun toneParameters(spec: EditSpec): Pair<Float, Float> {
    val gain = 1f + spec.contrast / 100f
    return gain to (128f * (1f-gain) + 255f * spec.brightness / 100f)
}
fun boundedDimensions(width: Int, height: Int, maxEdge: Int = 2048): Pair<Int, Int> {
    require(width > 0 && height > 0 && maxEdge > 0)
    val edge = maxOf(width, height)
    return if (edge <= maxEdge) width to height else
        maxOf(1, (width.toLong() * maxEdge / edge).toInt()) to
        maxOf(1, (height.toLong() * maxEdge / edge).toInt())
}
fun outputName(id: UUID): String = "Gallery-edited-" + id.toString() + ".jpg"

private fun decodePhoto(resolver: ContentResolver, uri: Uri): Bitmap {
    if (Build.VERSION.SDK_INT < 29) error("Photo editing requires Android 10 or later")
    return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val (width, height) = boundedDimensions(info.size.width, info.size.height)
        decoder.setTargetSize(width, height)
    }
}

private fun transformPhoto(source: Bitmap, spec: EditSpec): Bitmap {
    val matrix = Matrix().apply {
        postRotate(spec.quarterTurns * 90f)
        if (spec.mirror) postScale(-1f, 1f)
    }
    val oriented = if (spec.quarterTurns == 0 && !spec.mirror) source else
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    val crop = if (spec.cropRatio == CropRatio.Freeform) freeformBounds(oriented.width, oriented.height, spec.freeform)
        else aspectCrop(oriented.width, oriented.height, spec.cropRatio)
    val cropped = Bitmap.createBitmap(oriented, crop.x, crop.y, crop.width, crop.height)
    if (oriented !== source && oriented !== cropped) oriented.recycle()
    if (!spec.adjusted) return cropped
    val (gain, shift) = toneParameters(spec)
    val tint = spec.warmth * 0.6f
    val color = ColorMatrix().apply {
        setSaturation(1f + spec.saturation / 100f)
        postConcat(ColorMatrix(floatArrayOf(
            gain,0f,0f,0f,shift+tint, 0f,gain,0f,0f,shift, 0f,0f,gain,0f,shift-tint, 0f,0f,0f,1f,0f)))
    }
    val adjusted = createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    Canvas(adjusted).drawBitmap(cropped, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(color) })
    if (cropped !== source) cropped.recycle()
    return adjusted
}

// Publish only a newly created row. The source URI is never opened for writing.
private fun saveNewCopy(resolver: ContentResolver, original: Uri, spec: EditSpec): Uri {
    if (Build.VERSION.SDK_INT < 29) error("Photo editing requires Android 10 or later")
    val source = decodePhoto(resolver, original)
    var transformed: Bitmap? = null
    try {
        val image = transformPhoto(source, spec)
        transformed = image
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, outputName(UUID.randomUUID()))
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GoreeCloud Gallery")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val destination = resolver.insert(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            ?: error("Could not create a new photo")
        var published = false
        try {
            resolver.openOutputStream(destination, "w")?.use {
                check(image.compress(Bitmap.CompressFormat.JPEG, 92, it))
            } ?: error("Could not write a new photo")
            check(resolver.update(destination, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null) == 1)
            published = true
            return destination
        } finally {
            if (!published) {
                // Cleanup is restricted to the newly inserted, app-owned pending row.
                runCatching { resolver.delete(destination, null, null) }
            }
        }
    } finally {
        if (transformed !== source) transformed?.recycle()
        source.recycle()
    }
}

@Composable
fun PhotoEditor(entry: MediaEntry, onClose: () -> Unit, onSaved: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var history by remember(entry.uri) { mutableStateOf(EditHistory()) }
    val spec = history.current
    var filtersOpen by remember(entry.uri) { mutableStateOf(false) }
    var showOriginal by remember(entry.uri) { mutableStateOf(false) }
    fun edit(next: EditSpec, gesture: String? = null) {
        history = history.commit(next, gesture)
    }
    fun finishGesture() { history = history.finishGesture() }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val canEdit = !saving && !showOriginal
    val requestedPreview = editorPreviewSpec(spec, showOriginal)
    val rendered by produceState<Pair<EditSpec, Bitmap>?>(null, entry.uri, requestedPreview) {
        value = null
        kotlinx.coroutines.delay(120)
        value = withContext(Dispatchers.IO) {
            try {
                val source = decodePhoto(resolver, entry.uri.toUri())
                val image = transformPhoto(source, requestedPreview)
                if (image !== source) source.recycle()
                requestedPreview to image
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { null }
        }
    }
    val preview = rendered?.takeIf { it.first == requestedPreview }?.second
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text("Edit photo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview?.let { Image(it.asImageBitmap(), if (showOriginal) "Original photo preview" else "Edited photo preview", Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit) }
                    ?: Text("Preview loading or unavailable")
                TextButton(enabled = !saving && (showOriginal || spec != EditSpec()), onClick = {
                    filtersOpen = false
                    finishGesture()
                    showOriginal = !showOriginal
                }) { Text(if (showOriginal) "Return to edits" else "View original") }
                if (showOriginal) Text("Original preview — editing paused", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = spec.quarterTurns != 0, enabled = canEdit, onClick = { edit(spec.rotate()) }, label = { Text("Rotate") })
                    FilterChip(selected = spec.mirror, enabled = canEdit, onClick = { edit(spec.flip()) }, label = { Text("Flip") })
                    TextButton(enabled = canEdit, onClick = {
                        val next = CropRatio.entries[(spec.cropRatio.ordinal + 1) % CropRatio.entries.size]
                        edit(spec.copy(square = false, ratio = next, freeform = FreeformCrop()))
                    }) { Text(spec.cropRatio.label) }
                }
                Text("Crop ratio: " + spec.cropRatio.label + " (tap ratio to change)")
                if (spec.cropRatio == CropRatio.Freeform) {
                    Text("Adjust each edge; rotate or flip resets the crop.")
                    CropEdgeSlider("Left", spec.freeform.left, 100 - spec.freeform.right - 10, canEdit, ::finishGesture) {
                        edit(history.current.copy(freeform = history.current.freeform.copy(left = it)), "left")
                    }
                    CropEdgeSlider("Right", spec.freeform.right, 100 - spec.freeform.left - 10, canEdit, ::finishGesture) {
                        edit(history.current.copy(freeform = history.current.freeform.copy(right = it)), "right")
                    }
                    CropEdgeSlider("Top", spec.freeform.top, 100 - spec.freeform.bottom - 10, canEdit, ::finishGesture) {
                        edit(history.current.copy(freeform = history.current.freeform.copy(top = it)), "top")
                    }
                    CropEdgeSlider("Bottom", spec.freeform.bottom, 100 - spec.freeform.top - 10, canEdit, ::finishGesture) {
                        edit(history.current.copy(freeform = history.current.freeform.copy(bottom = it)), "bottom")
                    }
                }
                AdjustmentSlider("Brightness", spec.brightness, canEdit, ::finishGesture) { edit(history.current.copy(brightness = it), "brightness") }
                AdjustmentSlider("Contrast", spec.contrast, canEdit, ::finishGesture) { edit(history.current.copy(contrast = it), "contrast") }
                AdjustmentSlider("Saturation", spec.saturation, canEdit, ::finishGesture) { edit(history.current.copy(saturation = it), "saturation") }
                AdjustmentSlider("Warmth", spec.warmth, canEdit, ::finishGesture) { edit(history.current.copy(warmth = it), "warmth") }
                Box {
                    OutlinedButton(enabled = canEdit, onClick = { filtersOpen = true }) {
                        Text("Filter: " + (PhotoFilter.entries.firstOrNull { it.matches(spec) }?.label ?: "Custom"))
                    }
                    DropdownMenu(expanded = filtersOpen, onDismissRequest = { filtersOpen = false }) {
                        PhotoFilter.entries.forEach { preset ->
                            DropdownMenuItem(text = { Text(preset.label) }, onClick = {
                                filtersOpen = false
                                edit(preset.applyTo(history.current))
                            })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(enabled = canEdit && history.past.isNotEmpty(), onClick = { history = history.undo() }) { Text("Undo") }
                    TextButton(enabled = canEdit && history.future.isNotEmpty(), onClick = { history = history.redo() }) { Text("Redo") }
                    TextButton(enabled = canEdit && spec != EditSpec(), onClick = { edit(EditSpec()) }) { Text("Reset") }
                }
                Text("Saves a new JPEG (up to 2048 pixels on the longest edge) in Pictures/GoreeCloud Gallery. Original remains unchanged. Transparency, animation and original embedded metadata are not preserved.", style = MaterialTheme.typography.bodySmall)
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = canEdit && preview != null && spec != EditSpec(), onClick = {
                saving = true
                error = null
                val requested = spec
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { saveNewCopy(resolver, entry.uri.toUri(), requested) }
                        onSaved()
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (_: Exception) { error = "Unable to save a copy. The original was not changed." }
                    finally { saving = false }
                }
            }) { Text("Save copy") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onClose) { Text("Cancel") } }
    )
}


@Composable
private fun AdjustmentSlider(label: String, value: Int, enabled: Boolean, onFinished: () -> Unit, onChange: (Int) -> Unit) {
    Text("$label: $value")
    Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) },
        valueRange = -100f..100f, steps = 19, enabled = enabled, onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
}

@Composable
private fun CropEdgeSlider(label: String, value: Int, maximum: Int, enabled: Boolean, onFinished: () -> Unit, onChange: (Int) -> Unit) {
    Text("$label trim: $value%")
    Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt().coerceIn(0, maximum)) },
        valueRange = 0f..maximum.coerceAtLeast(1).toFloat(), enabled = enabled && maximum > 0, onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label crop edge" })
}
