package com.goreecloud.gallery

import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.os.Build
import androidx.core.graphics.createBitmap
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

class PrivatePhotoProvider : FileProvider()

internal const val PRIVATE_SHARE_EDGE = 2048
private const val MAX_SHARE_BYTES = 32L * 1024 * 1024
private const val MAX_CACHE_BYTES = 64L * 1024 * 1024
private const val RETENTION_MS = 24L * 60 * 60 * 1000
private val shareName = Regex("Photo-[a-f0-9-]{36}\\.png")
internal fun privateShareSupported(entry: MediaEntry): Boolean =
    entry.mime.lowercase(java.util.Locale.ROOT) in setOf("image/jpeg","image/png","image/webp","image/heic","image/heif")

/** Generated PNG must contain only pixel data and standard fixed-length color fields.
 * This is a metadata policy check, not a general PNG decoder. Unknown chunks fail closed.
 */
internal fun privatePngAllowed(input: InputStream): Boolean = runCatching {
    val stream = DataInputStream(input)
    val signature = ByteArray(8).also { stream.readFully(it) }
    require(signature.contentEquals(byteArrayOf(-119,80,78,71,13,10,26,10)))
    var header = false
    var pixels = false
    var total = 8L
    var chunks = 0
    val fields = mapOf("sRGB" to 1, "gAMA" to 4, "cHRM" to 32, "sBIT" to 4, "pHYs" to 9)
    val buffer = ByteArray(8192)
    while (true) {
        require(++chunks <= 8192)
        val length = stream.readInt()
        require(length >= 0 && length.toLong() <= MAX_SHARE_BYTES)
        total += length.toLong() + 12
        require(total <= MAX_SHARE_BYTES)
        val kind = String(ByteArray(4).also { stream.readFully(it) }, Charsets.US_ASCII)
        require(header || kind == "IHDR")
        when (kind) {
            "IHDR" -> { require(!header && length == 13); header = true }
            "IDAT" -> { require(header && length > 0); pixels = true }
            "IEND" -> { require(header && pixels && length == 0); stream.readInt(); return@runCatching stream.read() == -1 }
            else -> require(!pixels && fields[kind] == length)
        }
        var remaining = length
        while (remaining > 0) {
            val n = minOf(remaining, buffer.size)
            stream.readFully(buffer, 0, n)
            remaining -= n
        }
        stream.readInt() // CRC is produced by the trusted platform encoder.
    }
    @Suppress("UNREACHABLE_CODE")
    false
}.getOrDefault(false)

private fun shareDirectory(context: Context) = File(context.cacheDir, "private-photo-shares")
private fun shareUri(context: Context, file: File) =
    FileProvider.getUriForFile(context, context.packageName + ".privatephotos", file)

internal fun cleanExpiredPrivateShares(context: Context, now: Long = System.currentTimeMillis()) {
    shareDirectory(context).listFiles().orEmpty().filter { it.isFile && shareName.matches(it.name) &&
        now - it.lastModified() >= RETENTION_MS }.forEach { file ->
        runCatching { context.revokeUriPermission(shareUri(context,file), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        file.delete()
    }
}

/** Only new pixels are written; original bytes, names and embedded metadata are never copied. */
internal fun preparePrivatePhoto(context: Context, entry: MediaEntry): File {
    if (Build.VERSION.SDK_INT < 28) error("Private photo sharing requires Android 9 or later")
    require(privateShareSupported(entry))
    cleanExpiredPrivateShares(context)
    val dir = shareDirectory(context)
    check(dir.isDirectory || dir.mkdir())
    val existing = dir.listFiles().orEmpty()
    require(existing.size < 8 && existing.sumOf { it.length() } <= MAX_CACHE_BYTES - MAX_SHARE_BYTES)
    val target = File(dir, "Photo-" + UUID.randomUUID() + ".png")
    try {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, entry.uri.toUri())) { decoder, info, _ ->
            require(!info.isAnimated)
            require(info.size.width > 0 && info.size.height > 0)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val (w,h) = boundedDimensions(info.size.width, info.size.height, PRIVATE_SHARE_EDGE)
            decoder.setTargetSize(w,h)
        }
        try {
            require(decoded.width in 1..PRIVATE_SHARE_EDGE && decoded.height in 1..PRIVATE_SHARE_EDGE)
            val pixels = createBitmap(decoded.width,decoded.height,Bitmap.Config.ARGB_8888)
            try {
                pixels.density = Bitmap.DENSITY_NONE
                Canvas(pixels).drawBitmap(decoded,0f,0f,null)
                check(target.createNewFile())
                target.outputStream().use { check(pixels.compress(Bitmap.CompressFormat.PNG,100,it)) }
            } finally { pixels.recycle() }
        } finally { decoded.recycle() }
        check(target.length() in 1..MAX_SHARE_BYTES && target.inputStream().use(::privatePngAllowed))
        return target
    } catch (failure: Throwable) {
        target.delete()
        throw failure
    }
}

internal fun launchPrivatePhotoChooser(context: Context, file: File) {
    require(file.parentFile == shareDirectory(context) && shareName.matches(file.name) && file.isFile)
    val uri = shareUri(context, file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("Photo",uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share private photo"))
}
