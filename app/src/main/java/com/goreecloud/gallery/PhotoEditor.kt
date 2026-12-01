package com.goreecloud.gallery

import android.content.ContentResolver
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class EditSpec(val quarterTurns: Int = 0, val mirror: Boolean = false, val square: Boolean = false) {
    fun rotate() = copy(quarterTurns = (quarterTurns + 1) % 4)
    fun flip() = copy(mirror = !mirror)
    fun crop() = copy(square = !square)
}
data class CropBounds(val x: Int, val y: Int, val width: Int, val height: Int)
fun centeredCrop(width: Int, height: Int, square: Boolean): CropBounds {
    require(width > 0 && height > 0)
    val edge = minOf(width, height)
    return if (square) CropBounds((width-edge)/2, (height-edge)/2, edge, edge)
    else CropBounds(0, 0, width, height)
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
    val crop = centeredCrop(oriented.width, oriented.height, spec.square)
    if (!spec.square) return oriented
    val result = Bitmap.createBitmap(oriented, crop.x, crop.y, crop.width, crop.height)
    if (oriented !== source && oriented !== result) oriented.recycle()
    return result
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
    var spec by remember(entry.uri) { mutableStateOf(EditSpec()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val preview by produceState<Bitmap?>(null, entry.uri, spec) {
        value = null
        value = withContext(Dispatchers.IO) {
            try {
                val source = decodePhoto(resolver, Uri.parse(entry.uri))
                val image = transformPhoto(source, spec)
                if (image !== source) source.recycle()
                image
            } catch (_: Exception) { null }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onClose() },
        title = { Text("Edit photo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preview?.let { Image(it.asImageBitmap(), "Edited photo preview", Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit) }
                    ?: Text("Preview loading or unavailable")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = spec.quarterTurns != 0, enabled = !saving, onClick = { spec = spec.rotate() }, label = { Text("Rotate") })
                    FilterChip(selected = spec.mirror, enabled = !saving, onClick = { spec = spec.flip() }, label = { Text("Flip") })
                    FilterChip(selected = spec.square, enabled = !saving, onClick = { spec = spec.crop() }, label = { Text("Square") })
                }
                TextButton(enabled = !saving && spec != EditSpec(), onClick = { spec = EditSpec() }) { Text("Reset edits") }
                Text("Saves a new JPEG (up to 2048 pixels on the longest edge) in Pictures/GoreeCloud Gallery. Original remains unchanged. Transparency, animation and original embedded metadata are not preserved.", style = MaterialTheme.typography.bodySmall)
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving && preview != null && spec != EditSpec(), onClick = {
                saving = true
                error = null
                val requested = spec
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { saveNewCopy(resolver, Uri.parse(entry.uri), requested) }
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
