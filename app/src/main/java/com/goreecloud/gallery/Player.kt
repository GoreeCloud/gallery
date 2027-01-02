// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Speeds = listOf(.25f, .5f, 1f, 1.5f, 2f)
private fun speedText(speed: Float) = when (speed) { .25f -> "¼×"; .5f -> "½×"; 1f -> "1×"; 1.5f -> "1½×"; else -> "2×" }

/** Reads only files that Android hands over. There is no part here that can use a web address. */
@OptIn(UnstableApi::class)
private fun player(context: Context, uri: Uri): ExoPlayer = ExoPlayer.Builder(context)
    .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
    .setHandleAudioBecomingNoisy(true).build().apply {
        setSeekParameters(SeekParameters.EXACT)
        setMediaSource(ProgressiveMediaSource.Factory { ContentDataSource(context) }.createMediaSource(MediaItem.fromUri(uri)))
        prepare()
    }

private class Clip(val strip: List<Bitmap>, val frame: Long)

private suspend fun clip(context: Context, uri: Uri): Clip = withContext(Dispatchers.IO) {
    val pictures = ArrayList<Bitmap>(); var frame = 33L
    runCatching {
        MediaMetadataRetriever().use { film ->
            film.setDataSource(context, uri)
            val length = film.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
            val frames = film.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull() ?: 0
            if (length > 0 && frames > 1) frame = (length / frames).coerceIn(4, 100)
            for (i in 0 until 8) {
                if (!isActive) break
                film.getScaledFrameAtTime(length * 1000 * i / 8, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 160)?.let { pictures += it }
            }
        }
    }
    Clip(pictures, frame)
}

private suspend fun still(context: Context, uri: Uri, at: Long): Bitmap? = withContext(Dispatchers.IO) {
    runCatching { MediaMetadataRetriever().use { it.setDataSource(context, uri); it.getFrameAtTime(at * 1000, MediaMetadataRetriever.OPTION_CLOSEST) } }.getOrNull()
}

/** Always dark, because a bright page around a video makes the video harder to see. */
@OptIn(UnstableApi::class)
@Composable
fun PlayerPage(
    uri: Uri, title: String, detail: String, choices: Choices, change: ((Choices) -> Choices) -> Unit,
    onBack: () -> Unit, onShare: (() -> Unit)?, onTrash: (() -> Unit)?, saveFrame: (suspend (Bitmap?, Long) -> Unit)?,
) = GalleryTheme(dark = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var resumeAt by rememberSaveable { mutableLongStateOf(0L) }
    var wanted by rememberSaveable { mutableStateOf(true) }
    var fill by rememberSaveable { mutableStateOf(false) }
    var speed by rememberSaveable { mutableStateOf(1f) }
    var controls by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(false) }
    var length by remember { mutableLongStateOf(0L) }
    var at by remember { mutableLongStateOf(resumeAt) }
    var shape by remember { mutableStateOf(16f / 9) }
    var problem by remember { mutableStateOf<String?>(null) }
    val film = remember(uri) { player(context, uri).also { it.seekTo(resumeAt) } }
    val clip by produceState<Clip?>(null, uri) { value = clip(context, uri) }

    DisposableEffect(film) {
        val watch = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: VideoSize) { if (size.height > 0) shape = size.width * size.pixelWidthHeightRatio / size.height }
            override fun onPlaybackStateChanged(state: Int) { if (film.duration > 0) length = film.duration }
            override fun onPlayerError(error: PlaybackException) { problem = "Gallery can’t play this video" }
        }
        film.addListener(watch)
        onDispose { resumeAt = film.currentPosition; film.removeListener(watch); film.release() }
    }
    LaunchedEffect(film, choices.soundOn, choices.repeatVideos, speed) {
        film.volume = if (choices.soundOn) 1f else 0f
        film.repeatMode = if (choices.repeatVideos) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        film.setPlaybackSpeed(speed)
    }
    LifecycleStartEffect(film) {
        if (wanted) film.play()
        onStopOrDispose { film.pause() }
    }
    LaunchedEffect(playing) { while (playing) { at = film.currentPosition; delay(50) } }
    LaunchedEffect(playing, controls) { if (playing && controls) { delay(3500); controls = false } }

    // The screen stays on while a video plays, and only then.
    val window = LocalActivity.current?.window
    DisposableEffect(playing) {
        if (playing) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    fun toggle() {
        if (film.isPlaying) { film.pause(); wanted = false } else {
            if (film.playbackState == Player.STATE_ENDED) film.seekTo(0)
            // After a problem, Play tries once more.
            if (film.playerError != null) { problem = null; film.prepare() }
            film.play(); wanted = true
        }
    }
    fun step(by: Long) { film.pause(); wanted = false; val to = (film.currentPosition + by).coerceIn(0, length.coerceAtLeast(0)); film.seekTo(to); at = to }
    fun seek(to: Long) { film.seekTo(to); at = to }

    @Composable fun picture(modifier: Modifier) {
        BoxWithConstraints(modifier.clipToBounds(), Alignment.Center) {
            val outer = maxWidth / maxHeight
            val wide = if (fill) shape < outer else shape > outer
            PlayerSurface(film, if (wide) Modifier.width(maxWidth).aspectRatio(shape) else Modifier.height(maxHeight).aspectRatio(shape, true), SURFACE_TYPE_TEXTURE_VIEW)
            problem?.let {
                Column(Modifier.background(Color.Black).padding(28.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Text(it, color = Paint.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("The file may be damaged, or your phone may not know this kind of video.", color = Paint.soft, fontSize = 16.sp, lineHeight = 24.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
    @Composable fun scrub() {
        Slider(at.toFloat().coerceIn(0f, length.coerceAtLeast(1).toFloat()), { seek(it.toLong()) }, Modifier.fillMaxWidth().semantics { contentDescription = "Position in the video" }, valueRange = 0f..length.coerceAtLeast(1).toFloat())
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(lengthText(at), color = Paint.text, fontSize = 15.sp); Text(lengthText(length), color = Paint.soft, fontSize = 15.sp)
        }
    }
    @Composable fun playButton() = Box(
        Modifier.size(76.dp).clip(RoundedCornerShape(38.dp)).background(Paint.brand).clickable(role = Role.Button) { toggle(); controls = true }
            .semantics { contentDescription = if (playing) "Pause" else "Play" }, Alignment.Center,
    ) { Icon(if (playing) Glyphs.Pause else Glyphs.Play, null, Modifier.size(32.dp), Paint.onBrand) }
    @Composable fun steps() = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        RoundButton(Glyphs.Fback, "One frame back", { step(-(clip?.frame ?: 33)) })
        playButton()
        RoundButton(Glyphs.Ffwd, "One frame forward", { step(clip?.frame ?: 33) })
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val sideways = maxWidth > maxHeight
        // Sideways, the video gets the whole screen. The bars of the phone come and go with the controls.
        DisposableEffect(sideways, controls || !playing) {
            val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (sideways && playing && !controls) bars?.hide(WindowInsetsCompat.Type.systemBars()) else bars?.show(WindowInsetsCompat.Type.systemBars())
            onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
        }
        if (sideways) {
            Box(Modifier.fillMaxSize().clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null, onClickLabel = "Show or hide the controls") { controls = !controls }.semantics { contentDescription = "Video" }) {
                picture(Modifier.fillMaxSize())
                if (controls || !playing) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .38f)).safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        RoundButton(Glyphs.Back, "Back", onBack)
                        Text(title, Modifier.weight(1f), Paint.text, fontSize = 18.sp, fontWeight = Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RoundButton(Glyphs.Fit, if (fill) "Show the whole picture" else "Fill screen", { fill = !fill })
                        RoundButton(Glyphs.Sound, if (choices.soundOn) "Turn sound off" else "Turn sound on", { change { it.copy(soundOn = !it.soundOn) } }, tint = if (choices.soundOn) Paint.text else Paint.soft)
                    }
                    Box(Modifier.align(Alignment.Center)) { steps() }
                    Column(Modifier.align(Alignment.BottomCenter)) { scrub() }
                }
            }
        } else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Glyphs.Back, "Back", onBack)
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(title, color = Paint.text, fontSize = 18.sp, fontWeight = Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail, color = Paint.soft, fontSize = 14.sp)
                }
                if (onShare != null) RoundButton(Glyphs.Share, "Share", onShare)
                if (onTrash != null) RoundButton(Glyphs.Trash, "Move to Trash", onTrash)
            }
            Box(Modifier.weight(1f).fillMaxWidth().clickable(onClickLabel = if (playing) "Pause" else "Play") { toggle() }.semantics { contentDescription = "Video" }) { picture(Modifier.fillMaxSize()) }
            Column(Modifier.widthIn(max = 640.dp).align(Alignment.CenterHorizontally).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                clip?.strip?.takeIf { it.isNotEmpty() }?.let { strip ->
                    Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))) {
                        strip.forEach { Image(it.asImageBitmap(), null, Modifier.weight(1f).height(52.dp), contentScale = ContentScale.Crop) }
                    }
                }
                scrub()
                steps()
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(4.dp)) {
                    val next = Speeds[(Speeds.indexOf(speed) + 1) % Speeds.size]
                    Tool(null, speedText(speed), "Speed", "Speed, " + speedText(speed), Modifier.weight(1f)) { speed = next }
                    Tool(Glyphs.Sound, null, if (choices.soundOn) "Sound" else "Muted", if (choices.soundOn) "Turn sound off" else "Turn sound on", Modifier.weight(1f), choices.soundOn) { change { it.copy(soundOn = !it.soundOn) } }
                    Tool(Glyphs.Fit, null, if (fill) "Fit screen" else "Fill screen", null, Modifier.weight(1f)) { fill = !fill }
                    if (saveFrame != null) Tool(Glyphs.Frame, null, "Save frame", null, Modifier.weight(1f)) {
                        film.pause(); wanted = false
                        val spot = film.currentPosition
                        scope.launch { saveFrame(still(context, uri, spot), spot) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector?, word: String?, label: String, spoken: String?, modifier: Modifier, on: Boolean = true, onClick: () -> Unit) {
    val ink = if (on) Paint.text else Paint.soft
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = 8.dp)
            .then(if (spoken != null) Modifier.semantics(mergeDescendants = true) { contentDescription = spoken } else Modifier),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.heightIn(min = 24.dp), Alignment.Center) {
            if (icon != null) Icon(icon, null, Modifier.size(24.dp), ink)
            if (word != null) Text(word, color = ink, fontSize = 18.sp, fontWeight = Strong)
        }
        Text(label, color = ink, fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}
