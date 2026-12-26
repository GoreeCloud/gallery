// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    private val vm: Model by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) asked = Widgets.routeIn(intent)
        setContent { Root() }
    }

    /** The page that a widget asks for. */
    private var asked by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); asked = Widgets.routeIn(intent) }

    /** The home screen comes next, so the widgets have to know what changed here. */
    override fun onStop() { super.onStop(); Widgets.refreshSoon(this) }

    @androidx.compose.runtime.Composable
    private fun Root() {
        val dark = isDark(vm.choices.look)
        val stack = rememberSaveable(saver = listSaver({ it.toList() }, { mutableStateListOf<String>().apply { addAll(it) } })) { mutableStateListOf("Photos") }
        val top = stack.last()
        val darkBars = dark || top.startsWith("play|") || !vm.choices.setupDone
        SideEffect {
            systemBars(darkBars)
        }

        var asks by rememberSaveable { mutableIntStateOf(0) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            vm.refresh()
            // Android stops asking after two times. Then only the settings page of the phone can change it.
            if (vm.library.access() == Access.None && asks > 2) openAppSettings(this)
        }
        val askAccess = { asks++; permission.launch(Library.wanted()) }
        LifecycleResumeEffect(Unit) { vm.refresh(); onPauseOrDispose { } }

        var question by remember { mutableStateOf<Question?>(null) }
        val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            question?.let { vm.answer(it, result.resultCode == Activity.RESULT_OK) }; question = null
        }
        LaunchedEffect(Unit) { vm.questions.collect { question = it; confirm.launch(IntentSenderRequest.Builder(it.sender).build()) } }
        val bar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { vm.messages.collectLatest { if (bar.showSnackbar(it.text, it.action, duration = if (it.action != null || it.text.length > 40) SnackbarDuration.Long else SnackbarDuration.Short) == SnackbarResult.ActionPerformed) it.act() } }

        GalleryTheme(dark) {
            Box(Modifier.fillMaxSize().background(Paint.canvas)) {
                if (!vm.choices.setupDone) Setup(vm, askAccess)
                else {
                    val pages = rememberSaveableStateHolder()
                    fun go(route: String) { stack += route }
                    fun back() { if (stack.size > 1) { pages.removeState(stack.last()); stack.removeAt(stack.lastIndex) } }
                    LaunchedEffect(asked) {
                        asked?.let { route -> stack.toSet().forEach { pages.removeState(it) }; vm.picked = emptyList(); stack.clear(); stack += if (route == "album|favorites") "Albums" else "Photos"; stack += route; asked = null }
                    }
                    BackHandler(stack.size > 1 || top != "Photos") { if (stack.size > 1) back() else stack[0] = "Photos" }
                    pages.SaveableStateProvider(top) {
                        val part = top.split('|')
                        when (part[0]) {
                            "view" -> ViewerFor(vm, part, ::go, ::back)
                            "play" -> PlayFor(vm, part, ::back)
                            "cover" -> CoverPage(vm, part.getOrElse(1) { "" }, ::back)
                            "set" -> SettingsPage(part.getOrElse(1) { "" }, vm, { if (it == "again") { stack.clear(); stack += "Photos"; vm.store.change { c -> c.copy(setupDone = false) } } else go("set|$it") }, ::back, askAccess)
                            else -> Home(vm, top, ::go, ::back, { stack.clear(); stack += it }, askAccess, { openAppSettings(this@MainActivity) })
                        }
                    }
                }
                SnackbarHost(bar, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 88.dp + 14.dp * (LocalDensity.current.fontScale - 1f).coerceAtLeast(0f)).widthIn(max = 520.dp)) { Snackbar(it, shape = RoundedCornerShape(26.dp)) }
            }
        }
    }
}

/** Makes the clock and the buttons of the phone readable on a light or dark page. */
fun ComponentActivity.systemBars(dark: Boolean) {
    val clear = android.graphics.Color.TRANSPARENT
    val style = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
    enableEdgeToEdge(style, style)
}

/** Shows one photo or video that another app opens with Gallery. It can only look at that one file. */
class OpenActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        systemBars(true)
        super.onCreate(savedInstanceState)
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data
        if (uri == null || uri.scheme != "content") { finish(); return }
        val video = (intent.type ?: runCatching { contentResolver.getType(uri) }.getOrNull()).orEmpty().startsWith("video/")
        val title = nameOf(uri)
        val store = (application as GalleryApp).choices
        setContent {
            if (video) PlayerPage(uri, title, "", store.now, store::change, { finish() }, null, null, null)
            else GalleryTheme(true) {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
                    ZoomPicture(uri, 0, title, {})
                    RoundButton(Glyphs.Back, "Back", { finish() }, Modifier.safeDrawingPadding().padding(12.dp), fill = Paint.bar)
                }
            }
        }
    }

    private fun nameOf(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.take(120)?.ifBlank { null } ?: "From another app"
}
