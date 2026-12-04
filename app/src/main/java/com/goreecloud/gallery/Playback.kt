package com.goreecloud.gallery

import androidx.core.net.toUri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import java.util.Locale

fun nextSlideshowPhoto(items: List<MediaEntry>, current: String): String? {
    val index = items.indexOfFirst { it.uri == current }
    if (index < 0) return null
    return items.drop(index + 1).firstOrNull { !it.video }?.uri
}

fun boundedSeek(position: Int, offset: Int, duration: Int): Int =
    (position.toLong() + offset).coerceIn(0L, duration.coerceAtLeast(0).toLong()).toInt()

fun playbackTime(milliseconds: Int): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    val hours = seconds / 3600
    return if (hours > 0) String.format(Locale.ROOT, "%d:%02d:%02d", hours, seconds / 60 % 60, seconds % 60)
    else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}

@Composable
fun LocalVideoPlayer(entry: MediaEntry, foreground: Boolean, modifier: Modifier = Modifier) {
    if (!foreground) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("Playback paused") }
        return
    }
    var retry by remember(entry.uri) { mutableIntStateOf(0) }
    key(entry.uri, retry) {
        var player by remember { mutableStateOf<VideoView?>(null) }
        var prepared by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var playing by remember { mutableStateOf(false) }
        var position by remember { mutableIntStateOf(0) }
        var duration by remember { mutableIntStateOf(0) }
        LaunchedEffect(player, prepared) {
            val view = player ?: return@LaunchedEffect
            if (!prepared) return@LaunchedEffect
            while (true) {
                position = runCatching { view.currentPosition }.getOrDefault(0)
                playing = runCatching { view.isPlaying }.getOrDefault(false)
                delay(300)
            }
        }
        Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AndroidView(modifier = Modifier.weight(1f).fillMaxWidth(), factory = { context ->
                VideoView(context).apply {
                    player = this
                    setOnPreparedListener { media ->
                        duration = media.duration.coerceAtLeast(0)
                        prepared = true
                    }
                    setOnCompletionListener {
                        playing = false
                        position = duration
                    }
                    setOnErrorListener { _, _, _ ->
                        failed = true
                        prepared = false
                        playing = false
                        true
                    }
                    setVideoURI(entry.uri.toUri())
                }
            }, onRelease = { view ->
                view.setOnPreparedListener(null)
                view.setOnCompletionListener(null)
                view.setOnErrorListener(null)
                view.stopPlayback()
                if (player === view) player = null
            })
            if (failed) {
                Text("Video unavailable or unsupported.", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { retry++ }) { Text("Retry") }
            } else if (!prepared) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Preparing video")
            } else {
                val total = duration.coerceAtLeast(1)
                LinearProgressIndicator(progress = { (position.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text(playbackTime(position) + " / " + playbackTime(duration))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(enabled = duration > 0, onClick = {
                        player?.seekTo(boundedSeek(position, -10000, duration))
                    }) { Text("−10 sec") }
                    Button(onClick = {
                        player?.let {
                            if (it.isPlaying) it.pause() else {
                                if (duration > 0 && position >= duration) it.seekTo(0)
                                it.start()
                            }
                            playing = it.isPlaying
                        }
                    }) { Text(if (playing) "Pause" else "Play") }
                    TextButton(enabled = duration > 0, onClick = {
                        player?.seekTo(boundedSeek(position, 10000, duration))
                    }) { Text("+10 sec") }
                }
            }
        }
    }
}
