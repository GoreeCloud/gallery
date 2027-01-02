// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What a photo says about how it was made. Nothing is guessed. */
suspend fun cameraFacts(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val time = exif.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, 0.0)
            val light = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, 0.0)
            val iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, 0)
            listOfNotNull(
                exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()?.take(60)?.ifEmpty { null },
                if (light > 0) "f/" + trimmed(light) else null,
                if (time > 0) (if (time < 1) "1/" + Math.round(1 / time) + " s" else trimmed(time) + " s") else null,
                if (iso > 0) "ISO $iso" else null,
            ).joinToString(", ").ifEmpty { null }
        }
    }.getOrNull()
}

private fun trimmed(value: Double) = "%.1f".format(value).removeSuffix(".0").removeSuffix(",0")

fun fileFacts(item: Media): String = listOfNotNull(
    if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else null,
    sizeText(item.size), item.mime.substringAfter('/').uppercase().ifEmpty { null },
).joinToString(", ")

fun dayTitle(item: Media, zone: ZoneId, today: LocalDate): String {
    val day = dayOf(item.taken, zone)
    return day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE, MMMM d" else "MMMM d, yyyy"))
}

fun clock(item: Media, zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(Instant.ofEpochMilli(item.taken).atZone(zone))

@Composable
fun ViewerPage(
    items: List<Media>, start: Media, zone: ZoneId, today: LocalDate, favorites: Set<String>,
    onBack: () -> Unit, onPlay: (Media) -> Unit, onFavorite: (Media) -> Unit,
    onShare: (Media) -> Unit, onAlbum: (Media) -> Unit, onTrash: (Media) -> Unit,
) {
    val first = remember { items.indexOfFirst { it.same(start) }.coerceAtLeast(0) }
    val pages = rememberPagerState(first) { items.size }
    var bars by rememberSaveable { mutableStateOf(true) }
    var details by rememberSaveable { mutableStateOf(false) }
    var zoomed by remember { mutableStateOf(false) }
    if (items.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    val item = items[pages.currentPage.coerceAtMost(items.lastIndex)]
    BackHandler(details) { details = false }

    // Keys work while the photo itself has the focus. Someone with a keyboard gets it there right away, and a finger changes nothing.
    val keys = LocalInputModeManager.current
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var larger by remember { mutableIntStateOf(0) }
    LaunchedEffect(item.key, keys.inputMode) { if (keys.inputMode == InputMode.Keyboard) runCatching { focus.requestFocus() } }
    fun press(e: KeyEvent): Boolean {
        val turn = e.key == Key.DirectionLeft || e.key == Key.DirectionRight
        // Holding an arrow goes on through the photos. Every other key counts once.
        if (e.type != KeyEventType.KeyDown || (!turn && e.nativeKeyEvent.repeatCount > 0)) return false
        when (e.key) {
            Key.DirectionLeft, Key.DirectionRight -> {
                val next = pages.targetPage + if ((e.key == Key.DirectionRight) != rtl) 1 else -1
                if (next in items.indices) { zoomed = false; scope.launch { pages.animateScrollToPage(next) } }
            }
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> if (item.video) return false else larger++
            Key.I -> { details = !details; bars = true }
            Key.F -> onFavorite(item)
            Key.Delete -> onTrash(item)
            else -> return false
        }
        return true
    }

    Box(Modifier.fillMaxSize().background(Paint.canvas)) {
        HorizontalPager(pages, Modifier.fillMaxSize().onKeyEvent(::press), key = { items.getOrNull(it)?.let { m -> "${m.id}${m.video}" } ?: it }, userScrollEnabled = !zoomed, beyondViewportPageCount = 0) { page ->
            val shown = items.getOrNull(page) ?: return@HorizontalPager
            val here = if (page == pages.currentPage) Modifier.focusRequester(focus) else Modifier
            Box(Modifier.fillMaxSize().padding(bottom = if (details) 360.dp else 0.dp)) {
                if (shown.video) {
                    AsyncImage(Thumb(shown), spoken(shown, zone), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    Box(
                        Modifier.align(Alignment.Center).size(76.dp).clip(RoundedCornerShape(38.dp)).background(Paint.brand)
                            .then(here).clickable(role = Role.Button) { onPlay(shown) }.semantics { contentDescription = "Play video" },
                        Alignment.Center,
                    ) { Icon(Glyphs.Play, null, Modifier.size(32.dp), Paint.onBrand) }
                } else ZoomPicture(shown.uri, shown.changed, spoken(shown, zone), onTap = { bars = !bars }, onUp = { details = true; bars = true }, onDown = { if (details) details = false }, onZoom = { if (page == pages.currentPage) zoomed = it }, modifier = here, larger = larger)
            }
        }

        AnimatedVisibility(bars, Modifier.align(Alignment.TopCenter), fadeIn(), fadeOut()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                RoundButton(Glyphs.Back, "Back", onBack, Modifier.shadow(4.dp, RoundedCornerShape(24.dp)), fill = Paint.bar)
                Box(Modifier.weight(1f))
                RoundButton(Glyphs.Info, if (details) "Hide details" else "Show details", { details = !details }, Modifier.shadow(4.dp, RoundedCornerShape(24.dp)), fill = Paint.bar)
                val loved = item.mark in favorites
                RoundButton(
                    if (loved) Glyphs.HeartFull else Glyphs.Heart, if (loved) "Remove from favorites" else "Add to favorites", { onFavorite(item) },
                    Modifier.shadow(4.dp, RoundedCornerShape(24.dp)), if (loved) Paint.brand else Paint.text, Paint.bar,
                )
            }
        }

        AnimatedVisibility(details, Modifier.align(Alignment.BottomCenter), slideInVertically { it }, slideOutVertically { it }) {
            Details(item, zone, today) { details = false }
        }

        AnimatedVisibility(bars, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
            BottomPill(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                PillItem(Glyphs.Share, "Share", { onShare(item) })
                PillItem(Glyphs.Plus, "Album", { onAlbum(item) })
                PillItem(Glyphs.Trash, "Trash", { onTrash(item) })
            }
        }
    }
}

@Composable
private fun Details(item: Media, zone: ZoneId, today: LocalDate, onClose: () -> Unit) {
    val context = LocalContext.current
    val camera by produceState<String?>(null, item.id) { value = if (item.video) null else cameraFacts(context, item.uri) }
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().shadow(16.dp, RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(Paint.sheet)
            .pointerInput(Unit) { detectTapGestures { } }.navigationBarsPadding(),
    ) {
        Box(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = "Hide the details" }.padding(top = 12.dp, bottom = 14.dp), Alignment.Center) {
            Box(Modifier.size(40.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(Paint.soft))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 108.dp), Arrangement.spacedBy(14.dp)) {
            Column {
                PageTitle(dayTitle(item, zone, today))
                Text(clock(item, zone) + ", " + item.album + " album", Modifier.padding(top = 4.dp), Paint.soft, fontSize = 16.sp)
            }
            Fact("Name", item.name)
            camera?.let { Fact("Camera", it) }
            if (item.video) Fact("Length", lengthText(item.length))
            Fact("File", fileFacts(item))
        }
    }
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }) {
        // Wide enough for the longest word, also with very large letters.
        Text(name, Modifier.width(96.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.4f)), Paint.soft, fontSize = 16.sp, lineHeight = 22.sp)
        Text(value, Modifier.weight(1f), Paint.text, fontSize = 16.sp, lineHeight = 22.sp)
    }
}

/** One photo. Two fingers or two taps make it larger, and one finger then moves it. A new number in [larger] does the same as two taps. */
@Composable
fun ZoomPicture(uri: Uri, version: Long, words: String, onTap: () -> Unit, onUp: () -> Unit = {}, onDown: () -> Unit = {}, onZoom: (Boolean) -> Unit = {}, modifier: Modifier = Modifier, larger: Int = 0) {
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var shift by remember(uri) { mutableStateOf(Offset.Zero) }
    var space by remember { mutableStateOf(IntSize.Zero) }
    var sharp by remember(uri) { mutableStateOf(false) }
    var broken by remember(uri) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun inside(next: Offset, size: Float): Offset {
        val x = space.width * (size - 1) / 2; val y = space.height * (size - 1) / 2
        return Offset(next.x.coerceIn(-x, x), next.y.coerceIn(-y, y))
    }
    fun apply(size: Float, move: Offset) {
        scale = size.coerceIn(1f, 10f); shift = inside(move, scale)
        if (scale > 1.3f) sharp = true
        onZoom(scale > 1.01f)
    }
    fun jump(size: Float, spot: Offset) {
        val from = scale; val old = shift
        val middle = Offset(space.width / 2f, space.height / 2f)
        val goal = inside((middle - spot) * (size - 1), size)
        scope.launch { animate(0f, 1f) { t, _ -> apply(from + (size - from) * t, old + (goal - old) * t) } }
    }

    val asked = remember(uri) { larger }
    LaunchedEffect(larger) { if (larger != asked) jump(if (scale > 1.01f) 1f else 2.5f, Offset(space.width / 2f, space.height / 2f)) }

    Box(
        modifier.fillMaxSize().focusable().onSizeChanged { space = it }
            .pointerInput(uri) {
                detectTapGestures(onTap = { onTap() }, onDoubleTap = { spot -> jump(if (scale > 1.01f) 1f else 2.5f, spot) })
            }
            .pointerInput(uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pull = Offset.Zero
                    var zooming = false
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1.01f) {
                            zooming = true
                            val by = event.calculateZoom(); val pan = event.calculatePan()
                            val center = event.calculateCentroid(useCurrent = false)
                            if (center != Offset.Unspecified) {
                                val next = (scale * by).coerceIn(1f, 10f)
                                val spot = center - Offset(size.width / 2f, size.height / 2f)
                                apply(next, (shift - spot) * (next / scale) + spot + pan)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!zooming) event.changes.firstOrNull()?.let { pull += it.position - it.previousPosition }
                    } while (event.changes.any { it.pressed })
                    val far = 72.dp.toPx()
                    if (!zooming && kotlin.math.abs(pull.y) > kotlin.math.abs(pull.x) * 2) { if (pull.y < -far) onUp() else if (pull.y > far) onDown() }
                }
            }
            .semantics {
                contentDescription = words
                customActions = listOf(CustomAccessibilityAction(if (scale > 1.01f) "Show the whole photo" else "Make larger") {
                    jump(if (scale > 1.01f) 1f else 2.5f, Offset(space.width / 2f, space.height / 2f)); true
                })
            },
    ) {
        val look = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = shift.x; translationY = shift.y }
        AsyncImage(remember(uri, version) { picture(context, uri, version, 0) }, null, look, contentScale = ContentScale.Fit, onError = { broken = true })
        if (sharp) AsyncImage(remember(uri, version) { picture(context, uri, version, 4096) }, null, look, contentScale = ContentScale.Fit)
        if (broken) Column(Modifier.align(Alignment.Center).padding(36.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Text("Gallery can’t open this photo", color = Paint.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("The file may be damaged, or your phone may not know this kind of photo. Gallery did not change it.", color = Paint.soft, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
        }
    }
}

/** [edge] is the longest side in pixels. Zero means as large as the screen needs. */
private fun picture(context: Context, uri: Uri, version: Long, edge: Int): ImageRequest = ImageRequest.Builder(context).data(uri)
    .memoryCacheKey("full-$uri-$version-$edge").crossfade(false).precision(Precision.INEXACT)
    .apply { if (edge > 0) size(edge, edge) }.build()
