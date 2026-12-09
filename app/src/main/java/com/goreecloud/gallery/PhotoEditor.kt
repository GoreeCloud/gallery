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
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import androidx.compose.ui.semantics.selected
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
    var tool by remember(entry.uri) { mutableStateOf("Adjust") }
    var adjustment by remember(entry.uri) { mutableStateOf("Brightness") }
    var exportDisclosure by remember(entry.uri) { mutableStateOf(false) }
    fun save() {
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
    }
    Dialog(onDismissRequest = { if (!saving) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !saving, dismissOnClickOutside = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val controlHeight = (maxHeight * 0.40f).coerceAtMost(300.dp)
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        GalleryIconButton(GalleryGlyph.Close, "Cancel editing", enabled = !saving, onClick = onClose)
                        Text("Edit photo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(enabled = canEdit && preview != null && spec != EditSpec(), onClick = { exportDisclosure = true }) { Text("Save copy") }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = canEdit && history.past.isNotEmpty(), onClick = { history = history.undo() }) { Text("Undo") }
                        TextButton(enabled = canEdit && history.future.isNotEmpty(), onClick = { history = history.redo() }) { Text("Redo") }
                        TextButton(enabled = !saving && (showOriginal || spec != EditSpec()), onClick = {
                            finishGesture(); showOriginal = !showOriginal
                        }) { Text(if (showOriginal) "Edited" else "Original") }
                        TextButton(enabled = canEdit && spec != EditSpec(), onClick = { edit(EditSpec()) }) { Text("Reset") }
                    }
                    GoreeCloudExpressiveTheme(darkTheme = true) {
                        Box(Modifier.weight(1f).fillMaxWidth().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                            preview?.let { Image(it.asImageBitmap(), if (showOriginal) "Original photo preview" else "Edited photo preview",
                                Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                                ?: Text("Preview loading or unavailable", color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
                    if (showOriginal) Text("Original · editing paused", style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    GalleryEditorModes(tool, canEdit) { name -> finishGesture(); tool = name }
                    HorizontalDivider()
                    key(tool) {
                        Column(Modifier.fillMaxWidth().heightIn(max = controlHeight).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            when (tool) {
                                "Adjust" -> {
                                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("Brightness", "Contrast", "Saturation", "Warmth").forEach { name ->
                                            TextButton(enabled = canEdit, onClick = { finishGesture(); adjustment = name },
                                                colors = ButtonDefaults.textButtonColors(contentColor = if (adjustment == name) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant),
                                                modifier = Modifier.semantics { selected = adjustment == name }) {
                                                Text(name, maxLines = 1)
                                            }
                                        }
                                    }
                                    when (adjustment) {
                                        "Brightness" -> AdjustmentSlider("Brightness", spec.brightness, canEdit, ::finishGesture) { edit(history.current.copy(brightness = it), "brightness") }
                                        "Contrast" -> AdjustmentSlider("Contrast", spec.contrast, canEdit, ::finishGesture) { edit(history.current.copy(contrast = it), "contrast") }
                                        "Saturation" -> AdjustmentSlider("Saturation", spec.saturation, canEdit, ::finishGesture) { edit(history.current.copy(saturation = it), "saturation") }
                                        "Warmth" -> AdjustmentSlider("Warmth", spec.warmth, canEdit, ::finishGesture) { edit(history.current.copy(warmth = it), "warmth") }
                                    }
                                }
                                "Crop" -> {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        TextButton(enabled = canEdit, onClick = { edit(spec.rotate()) }) { Text("Rotate") }
                                        TextButton(enabled = canEdit, onClick = { edit(spec.flip()) }) { Text("Flip") }
                                        Box {
                                            TextButton(enabled = canEdit, onClick = { filtersOpen = true }) { Text(spec.cropRatio.label) }
                                            DropdownMenu(expanded = filtersOpen, onDismissRequest = { filtersOpen = false }) {
                                                CropRatio.entries.forEach { ratio ->
                                                    DropdownMenuItem(text = { Text(ratio.label) }, onClick = {
                                                        filtersOpen = false; edit(spec.copy(square = false, ratio = ratio, freeform = FreeformCrop()))
                                                    })
                                                }
                                            }
                                        }
                                    }
                                    if (spec.cropRatio == CropRatio.Freeform) {
                                        CropEdgeSlider("Left", spec.freeform.left, 100 - spec.freeform.right - 10, canEdit, ::finishGesture) { edit(history.current.copy(freeform = history.current.freeform.copy(left = it)), "left") }
                                        CropEdgeSlider("Right", spec.freeform.right, 100 - spec.freeform.left - 10, canEdit, ::finishGesture) { edit(history.current.copy(freeform = history.current.freeform.copy(right = it)), "right") }
                                        CropEdgeSlider("Top", spec.freeform.top, 100 - spec.freeform.bottom - 10, canEdit, ::finishGesture) { edit(history.current.copy(freeform = history.current.freeform.copy(top = it)), "top") }
                                        CropEdgeSlider("Bottom", spec.freeform.bottom, 100 - spec.freeform.top - 10, canEdit, ::finishGesture) { edit(history.current.copy(freeform = history.current.freeform.copy(bottom = it)), "bottom") }
                                    }
                                }
                                "Filters" -> Column(Modifier.selectableGroup()) {
                                    PhotoFilter.entries.forEach { preset ->
                                        val chosen = preset.matches(spec)
                                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                            selected = chosen, enabled = canEdit, role = Role.RadioButton,
                                            onClick = { edit(preset.applyTo(history.current)) }).padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            RadioButton(selected = chosen, onClick = null, enabled = canEdit)
                                            Text(preset.label, style = MaterialTheme.typography.bodyLarge,
                                                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (exportDisclosure) AlertDialog(onDismissRequest = { exportDisclosure = false },
            title = { Text("Save a new copy?") },
            text = { Text("Creates a JPEG up to 2048 pixels in Pictures/GoreeCloud Gallery. Original stays unchanged. Transparency, animation and embedded metadata are not preserved.") },
            confirmButton = { TextButton(enabled = canEdit && preview != null && spec != EditSpec(), onClick = { exportDisclosure = false; save() }) { Text("Save copy") } },
            dismissButton = { TextButton(onClick = { exportDisclosure = false }) { Text("Cancel") } })
    }
}


@Composable
private fun AdjustmentSlider(label: String, value: Int, enabled: Boolean, onFinished: () -> Unit, onChange: (Int) -> Unit) {
    Text("$label: $value")
    Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt()) },
        valueRange = -100f..100f, steps = 0, enabled = enabled, onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
}

@Composable
private fun CropEdgeSlider(label: String, value: Int, maximum: Int, enabled: Boolean, onFinished: () -> Unit, onChange: (Int) -> Unit) {
    Text("$label trim: $value%")
    Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt().coerceIn(0, maximum)) },
        valueRange = 0f..maximum.coerceAtLeast(1).toFloat(), enabled = enabled && maximum > 0, onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label crop edge" })
}
