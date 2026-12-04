package com.goreecloud.gallery

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.collect
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.net.toUri
import androidx.core.content.edit
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var revision by mutableIntStateOf(0)
    private var foreground by mutableStateOf(false)
    private var barCanvas: Int? = null
    private var lightBarCanvas = true

    private fun applyGallerySystemBars() {
        val canvas = barCanvas ?: return
        // The app owns a solid canvas and reserves the real system insets.
        // Avoid a second platform scrim over the protected three-button area.
        window.setBackgroundDrawable(canvas.toDrawable())
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBarCanvas
            isAppearanceLightNavigationBars = lightBarCanvas
        }
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyGallerySystemBars()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Match system icon contrast to the same light/dark preference as the shared theme.
        enableEdgeToEdge()
        setContent {
            GoreeCloudExpressiveTheme {
                val canvas = MaterialTheme.colorScheme.background
                SideEffect {
                    barCanvas = canvas.toArgb()
                    lightBarCanvas = canvas.luminance() > 0.5f
                    applyGallerySystemBars()
                }
                Surface(Modifier.fillMaxSize(), color = canvas) {
                    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                        Gallery(revision, foreground) { revision++ }
                    }
                }
            }
        }
    }
    override fun onResume() { super.onResume(); revision++; foreground = true }
    override fun onPause() { foreground = false; super.onPause() }
}

private fun Activity.allowed(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
private fun Activity.permissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Gallery(revision: Int, foreground: Boolean, refresh: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val prefs = remember { activity.getSharedPreferences("gallery-local", 0) }
    val collectionPrefs = remember { activity.getSharedPreferences("gallery-collections-v1", 0) }
    var collections by remember { mutableStateOf(runCatching { decodeCollections(collectionPrefs.getStringSet("records", emptySet())!!.toSet()) }.getOrNull()) }
    val tagPrefs = remember { activity.getSharedPreferences("gallery-tags-v1", 0) }
    var tags by remember { mutableStateOf(runCatching { decodeCollections(tagPrefs.getStringSet("records", emptySet())!!.toSet()) }.getOrNull()) }
    var tagTargets by remember(revision, foreground) { mutableStateOf<Set<String>?>(null) }
    var tagName by remember { mutableStateOf("") }
    var activeTagId by remember { mutableStateOf<String?>(null) }
    val annotationPrefs = remember { activity.getSharedPreferences("gallery-annotations-v1", 0) }
    var annotations by remember { mutableStateOf(runCatching { decodeAnnotations(annotationPrefs.getStringSet("records", emptySet())!!.toSet()) }.getOrNull()) }
    var annotationTarget by remember(revision, foreground) { mutableStateOf<MediaEntry?>(null) }
    var searchHelp by remember { mutableStateOf(false) }
    var collectionId by remember { mutableStateOf<String?>(null) }
    var smartRule by remember { mutableStateOf<SmartRule?>(null) }
    val rulePrefs = remember { activity.getSharedPreferences("gallery-smart-rules-v1", 0) }
    var savedRules by remember { mutableStateOf(runCatching { decodeSavedRules(rulePrefs.getStringSet("records", emptySet())!!.toSet()) }.getOrNull()) }
    var savedRuleId by remember { mutableStateOf<String?>(null) }
    val smartToday = remember(revision) { java.time.LocalDate.now() }
    var collectionTargets by remember(revision, foreground) { mutableStateOf<Set<String>?>(null) }
    var collectionName by remember { mutableStateOf("") }
    var collectionRename by remember(revision, foreground) { mutableStateOf<String?>(null) }
    var collectionCreate by remember(revision, foreground) { mutableStateOf(false) }
    var collectionDelete by remember(revision, foreground) { mutableStateOf<String?>(null) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet())!!.toSet()) }
    var hidden by remember { mutableStateOf(prefs.getStringSet("hiddenMedia", emptySet())!!.toSet()) }
    var archived by remember { mutableStateOf(prefs.getStringSet("archivedMedia", emptySet())!!.toSet()) }
    var tab by remember { mutableStateOf("Photos") }
    var filter by remember { mutableStateOf(MediaFilter.All) }
    var query by remember { mutableStateOf("") }
    var album by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<String?>(null) }
    var slideshow by remember { mutableStateOf(false) }
    var duplicatesOpen by remember { mutableStateOf(false) }
    var duplicateResult by remember { mutableStateOf<DuplicateResult?>(null) }
    var duplicateScanning by remember { mutableStateOf(false) }
    var duplicateError by remember { mutableStateOf(false) }
    var slideSeconds by remember { mutableIntStateOf(5) }
    var selection by remember { mutableStateOf(emptySet<String>()) }
    var selectionMode by remember { mutableStateOf(false) }
    var comparison by remember(revision, foreground) { mutableStateOf<List<MediaEntry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadedItems by remember { mutableStateOf(emptyList<MediaEntry>()) }
    var loadedRevision by remember { mutableIntStateOf(-1) }
    var loadedAccess by remember { mutableStateOf(false to false) }
    var pendingShare by remember { mutableStateOf<Set<String>?>(null) }
    var privateShareRequest by remember(revision, foreground, tab) { mutableStateOf<MediaEntry?>(null) }
    var privateShareBusy by remember { mutableStateOf(false) }
    var editorUri by remember { mutableStateOf<String?>(null) }
    var copyTargets by remember { mutableStateOf<Set<String>?>(null) }
    var copyAlbumName by remember { mutableStateOf("") }
    var copyBusy by remember { mutableStateOf(false) }
    var copyResult by remember { mutableStateOf<String?>(null) }
    var selectionMenu by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var libraryMenu by remember(tab, foreground) { mutableStateOf(false) }
    var libraryChoice by remember(tab, foreground) { mutableStateOf<String?>(null) }
    var clearFavoritesConfirm by remember { mutableStateOf(false) }
    var cornersOpen by remember { mutableStateOf(false) }
    var photoCorners by remember { mutableStateOf(photoCornersFromPreference(prefs.getString("photoCorners", null))) }
    var photoSpacing by remember { mutableStateOf(photoSpacingFromPreference(prefs.getString("photoSpacing", null))) }
    var timelineOrder by remember { mutableStateOf(timelineOrderFromPreference(prefs.getString("timelineOrder", null))) }
    var appearanceChoice by remember { mutableStateOf<String?>(null) }
    var contextUri by remember(revision, foreground, tab) { mutableStateOf<String?>(null) }
    var contextDetailsUri by remember(revision, foreground, tab) { mutableStateOf<String?>(null) }
    var batchHideTargets by remember(revision, foreground, tab) { mutableStateOf<Set<String>?>(null) }
    var albumTrashPlan by remember(revision, foreground) { mutableStateOf<AlbumTrashPlan?>(null) }
    var albumTrashBusy by remember { mutableStateOf(false) }
    val galleryScope = rememberCoroutineScope()
    var trashEntries by remember { mutableStateOf(emptyList<MediaEntry>()) }
    var trashRevision by remember { mutableIntStateOf(-1) }
    var trashAccess by remember { mutableStateOf(false to false) }
    var trashError by remember { mutableStateOf(false) }
    var density by remember { mutableStateOf(GridDensity.entries.firstOrNull { it.name == prefs.getString("density", "") } ?: GridDensity.Standard) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val trash = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) { opened = null; selection = emptySet(); selectionMode = false; refresh() }
    }
    val albumTrash = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            album = null; opened = null; selection = emptySet(); query = ""; searchOpen = false
        }
        refresh()
    }
    fun fullLibraryAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= 33) activity.allowed(Manifest.permission.READ_MEDIA_IMAGES) &&
            activity.allowed(Manifest.permission.READ_MEDIA_VIDEO)
        else activity.allowed(Manifest.permission.READ_EXTERNAL_STORAGE)
    var mediaChanges by remember { mutableLongStateOf(0L) }
    var appliedChanges by remember { mutableLongStateOf(0L) }
    val old = Build.VERSION.SDK_INT < 33 && activity.allowed(Manifest.permission.READ_EXTERNAL_STORAGE)
    val partial = Build.VERSION.SDK_INT >= 34 && activity.allowed(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    val photos = old || activity.allowed(Manifest.permission.READ_MEDIA_IMAGES) || partial
    val videos = old || activity.allowed(Manifest.permission.READ_MEDIA_VIDEO) || partial
    // Listen only while Gallery is visible and the corresponding access is authorized.
    // Notifications are hints, not data: always requery with the existing permission gates.
    DisposableEffect(activity, foreground, photos, videos) {
        val resolver = activity.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { mediaChanges++ }
            override fun onChange(selfChange: Boolean, uri: Uri?) { mediaChanges++ }
        }
        var registered = false
        if (foreground && (photos || videos)) {
            try {
                if (photos) {
                    resolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
                    registered = true
                }
                if (videos) {
                    resolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
                    registered = true
                }
            } catch (_: SecurityException) {
                // Manual refresh and resume revalidation remain available.
            } catch (_: IllegalArgumentException) {
                // Provider unavailable; resume/manual refresh remain available.
            }
        }
        onDispose { if (registered) resolver.unregisterContentObserver(observer) }
    }
    val refreshAllowed = foreground && !copyBusy && !privateShareBusy && privateShareRequest == null && !albumTrashBusy && editorUri == null &&
        copyTargets == null && pendingShare == null && collectionTargets == null && tagTargets == null && annotationTarget == null &&
        albumTrashPlan == null && batchHideTargets == null && !loading
    LaunchedEffect(refreshAllowed) {
        if (refreshAllowed) snapshotFlow { mediaChanges }.collect { seen ->
            if (seen != appliedChanges) {
                delay(750)
                appliedChanges = mediaChanges
                refresh()
            }
        }
    }
    // Never render or share the previous permission snapshot while a resume/reselection is revalidated.
    val ready = loadedRevision == revision && loadedAccess == (photos to videos)
    val allItems = if (ready) loadedItems else emptyList()
    val activeCollection = collections?.firstOrNull { it.id == collectionId }
    val activeTag = tags?.firstOrNull { it.id == activeTagId }
    val activeSavedRule = savedRules?.firstOrNull { it.id == savedRuleId }
    val items = remember(allItems, hidden, archived, tab, activeCollection, activeTag, smartRule, smartToday, activeSavedRule, tags, annotations) {
        val scoped = scopedCollection(allItems, hidden, archived, libraryScope(tab))
        when (tab) {
            "Collection" -> activeCollection?.let { visibleCollection(it, scoped) }.orEmpty()
            "Tag" -> activeTag?.let { visibleCollection(it, scoped) }.orEmpty()
            "Saved collection" -> savedRuleMedia(activeSavedRule, scoped, tags, ZoneId.systemDefault(), annotations)
            "Smart collection" -> smartRule?.let { rule -> scoped.filter { matchesSmartRule(it, rule, smartToday, ZoneId.systemDefault()) } }.orEmpty()
            else -> scoped
        }
    }
    LaunchedEffect(revision, photos, videos) {
        loading = true
        error = null
        try {
            val fresh = mediaProviderCall { signal -> readMedia(activity.contentResolver, photos, videos, signal = signal) }
            loadedItems = fresh
            loadedAccess = photos to videos
            loadedRevision = revision
            val scoped = scopedCollection(fresh, hidden, archived, libraryScope(tab))
            val allowed = when (tab) {
                "Collection" -> collections?.firstOrNull { it.id == collectionId }?.let { visibleCollection(it, scoped) }.orEmpty()
                "Tag" -> tags?.firstOrNull { it.id == activeTagId }?.let { visibleCollection(it, scoped) }.orEmpty()
                "Saved collection" -> savedRuleMedia(savedRules?.firstOrNull { it.id == savedRuleId }, scoped, tags, ZoneId.systemDefault(), annotations)
                "Smart collection" -> smartRule?.let { rule -> scoped.filter { matchesSmartRule(it, rule, smartToday, ZoneId.systemDefault()) } }.orEmpty()
                else -> scoped
            }
            val allowedUris = allowed.map { it.uri }.toSet()
            pendingShare = pendingShare?.takeIf { it.isNotEmpty() && allowedUris.containsAll(it) }
            if (!allowedUris.containsAll(selection)) { selection = emptySet(); selectionMode = false }
            if (copyTargets?.all { it in allowedUris } == false) copyTargets = null
            if (opened !in allowedUris) opened = null
            if (editorUri !in allowedUris) editorUri = null
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { loadedItems = emptyList(); loadedAccess = photos to videos; loadedRevision = revision; opened = null; selection = emptySet(); pendingShare = null; copyTargets = null; error = "Unable to read media. Review access and try again." }
        finally { loading = false }
    }
    val trashReady = trashRevision == revision && trashAccess == (photos to videos)
    LaunchedEffect(tab, revision, photos, videos) {
        if (tab != "Trash") return@LaunchedEffect
        trashRevision = -1
        trashError = false
        try {
            trashEntries = mediaProviderCall { signal -> readMedia(activity.contentResolver, photos, videos, trashed = true, signal = signal) }
            trashAccess = photos to videos
            trashRevision = revision
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { trashEntries = emptyList(); trashError = true }
    }
    fun restore(entry: MediaEntry) {
        if (Build.VERSION.SDK_INT < 30 || !trashReady || trashEntries.none { it.uri == entry.uri }) return
        try {
            val pending = MediaStore.createTrashRequest(activity.contentResolver, listOf(entry.uri.toUri()), false)
            trash.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } catch (_: Exception) { error = "Could not request restoration. No permanent deletion was attempted." }
    }
    fun canActOnMedia(): Boolean = ready && foreground && !loading && !copyBusy && !privateShareBusy && !albumTrashBusy
    fun chooseTags(uris: Set<String>) {
        if (tags == null || !canActOnMedia() || exactMediaSelection(items, uris, MAX_COLLECTION_MEMBERS) == null ||
            uris.any { it in hidden || it in archived }) {
            error = "Select up to 500 accessible, visible items. Tags must be available."
            return
        }
        tagName = ""; tagTargets = uris.toSet()
    }
    fun applyTag(add: Boolean) {
        val targets = tagTargets ?: return
        val existing = tags ?: return
        val entries = exactMediaSelection(items, targets, MAX_COLLECTION_MEMBERS)
        if (!canActOnMedia() || entries == null || targets.any { it in hidden || it in archived }) {
            tagTargets = null; error = "Media access changed. Select the items again."; return
        }
        val changed = changeTag(existing, tagName.trim(), entries, add)
        if (changed == null) {
            error = "Invalid tag or local tag limit reached."
            return
        }
        tagPrefs.edit { putStringSet("records", encodeCollections(changed)) }
        tags = changed.sortedBy { it.title.lowercase(java.util.Locale.ROOT) }
        tagTargets = null; tagName = ""
        if (searchOpen || tab == "Tag" || tab == "Saved collection") { selection = emptySet(); selectionMode = false; if (tab == "Saved collection" || !add && tab == "Tag") opened = null }
    }
    fun saveCollections(next: List<VirtualCollection>): Boolean {
        if (collections == null || !foreground || !validCollections(next)) {
            error = "Collections are unavailable or the local collection limit has been reached."
            return false
        }
        collectionPrefs.edit { putStringSet("records", encodeCollections(next)) }
        collections = next.sortedBy { it.title.lowercase(java.util.Locale.ROOT) }
        return true
    }
    fun chooseCollection(uris: Set<String>) {
        if (collections == null || !canActOnMedia() || exactMediaSelection(items, uris, MAX_COLLECTION_MEMBERS) == null ||
            uris.any { it in hidden || it in archived }) {
            error = "Select up to 500 accessible, visible media items."
            return
        }
        collectionTargets = uris.toSet()
        collectionName = ""
    }
    fun selectItem(uri: String) {
        if (!canActOnMedia()) return
        if (uri !in selection && selection.size >= ALBUM_TRASH_LIMIT) { error = "Select up to 2000 items at a time."; return }
        selection = toggleSelection(selection, uri)
    }
    fun setFavorites(uris: Set<String>, marked: Boolean) {
        if (!canActOnMedia() || exactMediaSelection(items, uris) == null) {
            error = "Selection or access changed. Select the media again."
            return
        }
        favorites = updatedMediaMarks(favorites, uris, marked)
        prefs.edit { putStringSet("favorites", favorites) }
    }
    fun favorite(uri: String) = setFavorites(setOf(uri), uri !in favorites)
    fun setHidden(uris: Set<String>, marked: Boolean) {
        if (!canActOnMedia() || exactMediaSelection(items, uris) == null) {
            error = "Selection or access changed. Select the media again."
            return
        }
        hidden = updatedMediaMarks(hidden, uris, marked)
        prefs.edit { putStringSet("hiddenMedia", hidden) }
        selection = selection - uris
        if (opened in uris) { opened = null; slideshow = false }
        if (editorUri in uris) editorUri = null
        if (pendingShare?.any { it in uris } == true) pendingShare = null
        if (copyTargets?.any { it in uris } == true) copyTargets = null
        contextUri = null; contextDetailsUri = null
    }
    fun setArchived(uris: Set<String>, marked: Boolean) {
        if (!canActOnMedia() || exactMediaSelection(items, uris) == null || uris.any { it in hidden }) {
            error = "Selection or access changed. Select visible media again."
            return
        }
        archived = updatedMediaMarks(archived, uris, marked)
        prefs.edit { putStringSet("archivedMedia", archived) }
        selection = selection - uris
        if (selection.isEmpty()) selectionMode = false
        if (opened in uris) { opened = null; slideshow = false }
        if (editorUri in uris) editorUri = null
        if (pendingShare?.any { it in uris } == true) pendingShare = null
        if (copyTargets?.any { it in uris } == true) copyTargets = null
        contextUri = null; contextDetailsUri = null
    }
    fun shareConfirmed(uris: Set<String>) {
        if (!canActOnMedia()) return
        val chosen = exactMediaSelection(items, uris)
        if (chosen == null) { error = "Selection or access changed. No sharing request was made."; return }
        val values = chosen.map { it.uri.toUri() }
        try {
            val intent = if (values.size == 1) Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_STREAM, values.first())
                type = chosen.first().mime
            } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(values)); type = "*/*"
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val clips = android.content.ClipData.newUri(activity.contentResolver, "Media", values.first())
            values.drop(1).forEach { clips.addItem(android.content.ClipData.Item(it)) }
            intent.clipData = clips
            activity.startActivity(Intent.createChooser(intent, "Share original media"))
        } catch (_: Exception) { error = "Sharing is unavailable." }
    }
    fun moveToTrash(uris: Set<String>) {
        if (Build.VERSION.SDK_INT < 30 || !canActOnMedia()) return
        val chosen = exactMediaSelection(items, uris)
        if (chosen == null) { error = "Select up to 2000 accessible items again. No trash request was made."; return }
        val values = chosen.map { it.uri.toUri() }
        try {
            val pending = MediaStore.createTrashRequest(activity.contentResolver, values, true)
            trash.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } catch (_: Exception) { error = "Could not request trash. No deletion was attempted." }
    }
    LaunchedEffect(duplicatesOpen, ready, foreground, revision, hidden, archived, tab) {
        duplicateResult = null
        duplicateError = false
        duplicateScanning = false
        if (!duplicatesOpen) return@LaunchedEffect
        if (!ready || !foreground) {
            duplicatesOpen = false
            return@LaunchedEffect
        }
        duplicateScanning = true
        try {
            duplicateResult = withContext(Dispatchers.IO) { scanDuplicates(activity.contentResolver, scopedCollection(allItems, hidden, archived, LibraryScope.Visible)) }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { duplicateError = true }
        finally { duplicateScanning = false }
    }
    if (duplicatesOpen && ready && foreground) {
        AlertDialog(
            onDismissRequest = { duplicatesOpen = false },
            title = { Text("Exact duplicate review") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Read-only comparison of accessible file bytes. No deletion, upload or saved fingerprints. Same-size candidates only; scans up to 500 candidates and 1 GiB.")
                    if (duplicateScanning) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("Checking files locally…")
                    }
                    if (duplicateError) Text("Scan could not finish. Try again.", color = MaterialTheme.colorScheme.error)
                    duplicateResult?.let { result ->
                        Text("${result.groups.size} matching groups • ${result.checked} checked")
                        Text("${result.unreadable} unreadable or size changed • ${result.omitted} skipped by limits",
                            style = MaterialTheme.typography.bodySmall)
                        Text("Matches concern Android-accessible bytes, not necessarily unredacted originals. No-match results do not prove the entire library is duplicate-free.",
                            style = MaterialTheme.typography.bodySmall)
                        DuplicateComparison(result.groups, favorites)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { duplicatesOpen = false }) { Text(if (duplicateScanning) "Cancel scan" else "Close") } }
        )
    }
    val activeFilter = if (tab == "Favorites") MediaFilter.Favorites else filter
    val parsedSearch = remember(query) { parseMediaSearch(query) }
    val filtered = remember(items, parsedSearch, activeFilter, favorites, album, tags, hidden, archived, annotations) {
        val eligible = filterMedia(items, "", activeFilter, favorites, album)
        // Tags are deliberately not searchable in the hidden/archive views.
        searchMedia(eligible, parsedSearch, if (tab == "Hidden media" || tab == "Archive") null else tags, ZoneId.systemDefault(), if (tab == "Hidden media" || tab == "Archive") null else annotations)
    }
    // The viewer, slideshow and timeline share the same ordering, including unknown dates.
    val visible = remember(filtered, timelineOrder) {
        orderedMediaDays(groupByDay(filtered, ZoneId.systemDefault()), timelineOrder).flatMap { it.entries }
    }
    val current = remember(items, opened) { items.firstOrNull { it.uri == opened } }
    val albumTrashContext by rememberUpdatedState(Triple(revision, foreground, tab))
    val latestHidden by rememberUpdatedState(hidden + archived)
    val albumTrashAvailable = Build.VERSION.SDK_INT >= 30 && fullLibraryAccess() &&
        ready && foreground && !loading && error == null && !copyBusy && !albumTrashBusy
    fun requestAlbumTrash(key: String) {
        if (!albumTrashAvailable) {
            error = "Album deletion requires a current library and full photo and video access."
            return
        }
        val plan = planAlbumTrash(allItems, key)
        if (plan == null) {
            error = "This album is empty or exceeds the 2000-item request limit. Select smaller groups of media."
            return
        }
        if (albumContainsHidden(plan, hidden + archived)) {
            error = "This album contains hidden or archived media. Restore those items to the visible library before deleting the whole album."
            return
        }
        albumTrashPlan = plan
    }
    if (albumTrashPlan != null && albumTrashAvailable && tab == "Albums") {
        val plan = requireNotNull(albumTrashPlan)
        AlertDialog(onDismissRequest = { albumTrashPlan = null },
            title = { Text("Delete album?") },
            text = { Text("Move all ${plan.entries.size} indexed photos and videos from “${plan.title}” to Android's trash? The album will disappear when no active media remain. This affects other gallery apps too. Android manages retention; other files in the folder are not removed.") },
            confirmButton = {
                TextButton(onClick = {
                    albumTrashPlan = null
                    albumTrashBusy = true
                    val originalContext = Triple(revision, foreground, tab)
                    galleryScope.launch {
                        try {
                            val fresh = mediaProviderCall { signal ->
                                readMedia(activity.contentResolver, true, true, signal = signal, requireComplete = true)
                            }
                            if (albumTrashContext != originalContext || !fullLibraryAccess() ||
                                !albumTrashStillMatches(plan, fresh) || albumContainsHidden(plan, latestHidden)) {
                                error = "Album contents or access changed. Refresh and review the album again."
                                refresh()
                            } else {
                                val pending = MediaStore.createTrashRequest(activity.contentResolver,
                                    plan.entries.map { it.uri.toUri() }, true)
                                albumTrash.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { error = "Could not request album deletion. No permanent deletion was attempted." }
                        finally { albumTrashBusy = false }
                    }
                }) { Text("Move album to trash") }
            },
            dismissButton = { TextButton(onClick = { albumTrashPlan = null }) { Text("Cancel") } })
    }
    val albumTitle = remember(items, album) { items.firstOrNull { it.albumKey == album }?.album }
    // Do not retain contextual media panels across permission revisions or foreground changes.
    var viewerMenu by remember(current?.uri, revision, foreground) { mutableStateOf(false) }
    var viewerDetails by remember(current?.uri, revision, foreground) { mutableStateOf(false) }
    annotationTarget?.let { entry ->
        if (canActOnMedia() && annotations != null && entry.uri !in hidden && entry.uri !in archived && items.any { it == entry }) {
            AnnotationDialog(entry, annotationFor(entry, annotations), onDismiss = { annotationTarget = null }, onSave = { rating, description ->
                val next = if (canActOnMedia() && items.any { it == entry } && entry.uri !in hidden && entry.uri !in archived)
                    annotations?.let { changeAnnotation(it, entry, rating, description) } else null
                if (next != null) {
                    annotationPrefs.edit { putStringSet("records", encodeAnnotations(next)) }
                    annotations = next
                    if (searchOpen || tab == "Saved collection") { selection = emptySet(); selectionMode = false; opened = null }
                    true
                } else false
            })
        } else SideEffect { annotationTarget = null }
    }
    if (viewerDetails && ready && foreground) current?.let { entry ->
        AlertDialog(onDismissRequest = { viewerDetails = false }, title = { Text("Media details") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    (mediaDetailRows(entry) + if (entry.uri !in hidden && entry.uri !in archived) annotationFor(entry, annotations)?.let { listOf("Local rating" to (if (it.rating == 0) "Unrated" else "${it.rating} / 5"), "Local description" to it.description) }.orEmpty() else emptyList()).forEach { (label, value) ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                            Text(value, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { viewerDetails = false }) { Text("Close") } },
            dismissButton = { if (canActOnMedia() && annotations != null && entry.uri !in hidden && entry.uri !in archived)
                TextButton(onClick = { viewerDetails = false; slideshow = false; annotationTarget = entry }) { Text("Rating and description") } })
    }
    LaunchedEffect(slideshow, ready, foreground, current?.uri, visible, slideSeconds, editorUri, copyTargets, pendingShare) {
        if (!slideshow) return@LaunchedEffect
        val uri = current?.uri
        if (!ready || !foreground || uri == null || current?.video != false ||
            editorUri != null || copyTargets != null || pendingShare != null || copyBusy) {
            slideshow = false
            return@LaunchedEffect
        }
        val next = nextSlideshowPhoto(visible, uri)
        if (next == null) {
            // Display the last frame for the same interval before stopping.
            delay(slideSeconds * 1000L)
            slideshow = false
        } else {
            delay(slideSeconds * 1000L)
            opened = next
        }
    }
    if (ready && Build.VERSION.SDK_INT >= 29) items.firstOrNull { it.uri == editorUri && !it.video }?.let { entry ->
        PhotoEditor(entry, onClose = { editorUri = null }, onSaved = {
            editorUri = null; error = null; refresh()
        })
    }
    fun chooseAlbumCopy(uris: Set<String>) {
        if (!ready || copyBusy || Build.VERSION.SDK_INT < 29) return
        val chosen = items.filter { it.uri in uris }
        if (chosen.isEmpty() || chosen.size != uris.size || chosen.size > ALBUM_COPY_LIMIT) {
            copyResult = "Select 1 to " + ALBUM_COPY_LIMIT + " accessible items at a time."
            return
        }
        if (chosen.any { copyExtension(it.mime) == null }) {
            copyResult = "One or more selected media formats are not supported for copying."
            return
        }
        copyAlbumName = ""
        copyTargets = uris
        copyResult = null
    }
    if (canActOnMedia()) copyTargets?.let { targets ->
        val chosen = items.filter { it.uri in targets }
        AlertDialog(onDismissRequest = { copyTargets = null },
            title = { Text("Copy to album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter a new or existing Gallery album name. Copies will be created in DCIM/GoreeCloud Gallery. Original files stay in place. Copies may contain embedded metadata; Android may redact some location data.")
                    OutlinedTextField(copyAlbumName, { copyAlbumName = it }, label = { Text("Album name") },
                        singleLine = true, isError = copyAlbumName.isNotEmpty() && !validAlbumName(copyAlbumName))
                    Text("Use 1–64 letters, numbers, spaces, underscores or hyphens. An album appears after its first successful copy.", style = MaterialTheme.typography.bodySmall)
                    Text("${chosen.size} selected", style = MaterialTheme.typography.labelLarge)
                }
            },
            confirmButton = {
                TextButton(enabled = validAlbumName(copyAlbumName) && chosen.size == targets.size && chosen.isNotEmpty(), onClick = {
                    val name = copyAlbumName
                    copyTargets = null
                    copyBusy = true
                    galleryScope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                copyToGalleryAlbum(activity.contentResolver, chosen, name)
                            }
                            copyResult = "${result.completed} verified copies saved; ${result.failed} failed. Originals unchanged."
                            selection = emptySet()
                            refresh()
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (_: Exception) { copyResult = "Copy interrupted. Completed copies may remain; originals unchanged." }
                        finally { copyBusy = false }
                    }
                }) { Text("Create copies") }
            },
            dismissButton = { TextButton(onClick = { copyTargets = null }) { Text("Cancel") } })
    }
    val privateShareItems by rememberUpdatedState(items)
    val privateShareContext by rememberUpdatedState(Triple(revision, foreground, tab))
    LaunchedEffect(activity) { withContext(Dispatchers.IO) { cleanExpiredPrivateShares(activity) } }
    LaunchedEffect(privateShareRequest, revision, foreground, tab) {
        val entry = privateShareRequest ?: return@LaunchedEffect
        if (!foreground || !ready || !photos || !privateShareSupported(entry) || Build.VERSION.SDK_INT < 28) return@LaunchedEffect
        val contextAtStart = Triple(revision, foreground, tab)
        var prepared: java.io.File? = null
        var handedOff = false
        privateShareBusy = true
        try {
            withContext(Dispatchers.IO) {
                val fresh = readMedia(activity.contentResolver, true, false, requireComplete = true)
                check(fresh.any { it == entry })
                prepared = preparePrivatePhoto(activity, entry)
            }
            check(privateShareContext == contextAtStart && privateShareItems.any { it == entry })
            launchPrivatePhotoChooser(activity, requireNotNull(prepared))
            handedOff = true
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { error = "Private copy unavailable. No original was shared." }
        finally {
            if (!handedOff) prepared?.delete()
            privateShareBusy = false
            privateShareRequest = null
        }
    }
    if (canActOnMedia()) pendingShare?.let { targets ->
        val single = exactMediaSelection(items, targets)?.singleOrNull()
        val privateAvailable = single != null && Build.VERSION.SDK_INT >= 28 && privateShareSupported(single)
        AlertDialog(onDismissRequest = { pendingShare = null },
            title = { Text("Share media") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (privateAvailable) {
                    Text("Private copy", style = MaterialTheme.typography.titleMedium)
                    Text("New PNG from pixels, up to 2048 px on the longest edge. Embedded source metadata and original filename are not copied. Animated files are refused. The image itself may reveal private information.")
                    Button(onClick = { slideshow = false; pendingShare = null; privateShareRequest = single }) { Text("Share private copy") }
                    Text("Temporary copies are kept in private cache and cleaned after 24 hours on a later launch or share. Recipients can retain their copies.", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                }
                Text("Original media", style = MaterialTheme.typography.titleMedium)
                Text("Original files may contain location or other embedded metadata. Nothing is sent unless you choose a recipient.")
            } },
            confirmButton = { TextButton(onClick = { pendingShare = null; shareConfirmed(targets) }) { Text("Share original") } },
            dismissButton = { TextButton(onClick = { pendingShare = null }) { Text("Cancel") } })
    }
    fun navigate(name: String) {
        trashRevision = -1; tab = name; album = null; collectionId = null; smartRule = null; filter = MediaFilter.All
        query = ""; searchOpen = false; selection = emptySet(); selectionMode = false; libraryMenu = false; albumTrashPlan = null
        opened = null; editorUri = null; pendingShare = null; copyTargets = null; contextUri = null; contextDetailsUri = null; batchHideTargets = null
        collectionTargets = null; collectionCreate = false; collectionRename = null; collectionDelete = null
        tagTargets = null; tagName = ""; searchHelp = false; activeTagId = null; comparison = null; savedRuleId = null; annotationTarget = null
    }
    fun back() {
        when {
            current != null -> { slideshow = false; opened = null }
            selectionMode -> { selection = emptySet(); selectionMode = false; selectionMenu = false }
            searchOpen -> { searchOpen = false; query = "" }
            album != null -> album = null
            tab == "Tag" -> navigate("Tags")
            tab == "Tags" -> navigate("Settings")
            tab == "Saved collection" -> navigate("Smart collections")
            tab == "Smart collection" -> navigate("Smart collections")
            tab == "Smart collections" -> navigate("Albums")
            tab == "Collection" -> navigate("Collections")
            tab == "Collections" -> navigate("Albums")
            tab == "Hidden media" || tab == "Archive" || tab == "Trash" || tab == "Library storage" -> navigate("Settings")
            tab == "Settings" -> navigate("Photos")
        }
    }
    fun addToCollection(id: String) {
        val targets = collectionTargets ?: return
        val existing = collections ?: return
        val target = existing.firstOrNull { it.id == id } ?: return
        val entries = exactMediaSelection(items, targets, MAX_COLLECTION_MEMBERS)
        if (!canActOnMedia() || entries == null || targets.any { it in hidden || it in archived }) {
            collectionTargets = null; error = "Selection changed. Select visible items again."; return
        }
        val changed = addCollectionMembers(target, entries)
        if (changed == null) { error = "This collection supports up to 500 media items."; return }
        if (saveCollections(existing.map { if (it.id == id) changed else it })) {
            collectionTargets = null; selection = emptySet(); selectionMode = false
        }
    }
    fun removeFromActive(uris: Set<String>) {
        val existing = collections ?: return
        val target = activeCollection ?: return
        if (!canActOnMedia() || exactMediaSelection(items, uris, MAX_COLLECTION_MEMBERS) == null) return
        if (saveCollections(existing.map { if (it.id == target.id) removeCollectionMembers(it, uris) else it })) {
            selection = emptySet(); selectionMode = false; opened = null
        }
    }
    fun setActiveCover(uri: String) {
        val target = activeCollection ?: return
        val existing = collections ?: return
        if (!canActOnMedia() || exactMediaSelection(items, setOf(uri)) == null) return
        saveCollections(existing.map { if (it.id == target.id) it.copy(cover = uri) else it })
    }
    if (tagTargets != null && canActOnMedia() && tags != null) {
        val targets = tagTargets.orEmpty()
        val selectedItems = exactMediaSelection(items, targets, MAX_COLLECTION_MEMBERS)
        val matching = remember(tags, selectedItems) { tags.orEmpty().filter { tag -> visibleCollection(tag, selectedItems.orEmpty()).isNotEmpty() } }
        AlertDialog(onDismissRequest = { tagTargets = null }, title = { Text("Manage tags") },
            text = { Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${galleryItemCount(targets.size)} · Local labels only", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(tagName, { tagName = it.take(64) }, singleLine = true, label = { Text("Tag name") })
                if (matching.isNotEmpty()) {
                    Text("Existing tags on selection", style = MaterialTheme.typography.labelLarge)
                    matching.forEach { tag ->
                        TextButton(onClick = { tagName = tag.title }) { Text(tag.title) }
                    }
                }
                Text("Tagging does not edit original files. Search using tag:Name or tag:\"Family trip\".", style = MaterialTheme.typography.bodySmall)
                if (selectedItems == null) Text("Media access changed. Cancel and select again.", color = MaterialTheme.colorScheme.error)
            } },
            confirmButton = { TextButton(enabled = selectedItems != null && validCollectionTitle(tagName.trim()), onClick = { applyTag(true) }) { Text("Add tag") } },
            dismissButton = { Row {
                TextButton(onClick = { tagTargets = null }) { Text("Cancel") }
                TextButton(enabled = selectedItems != null && matching.any { it.title.equals(tagName.trim(), true) }, onClick = { applyTag(false) }) { Text("Remove tag") }
            } })
    }
    if (searchHelp && foreground && searchOpen) {
        AlertDialog(onDismissRequest = { searchHelp = false }, title = { Text("Search filters") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Combine terms to narrow results. Dates use the device's local time zone.")
                Text("tag:\"Family trip\" — exact local tag")
                Text("type:video or type:jpg — media type")
                Text("after:2026-01-01 — on or after this date")
                Text("before:2027-01-01 — earlier than this date")
                Text("minmb:10 — at least 10 MiB")
                Text("rating:5 — exact local rating; 0 means unrated")
                Text("description:\"Family trip\" — local description contains phrase")
                Text("\"holiday photos\" — matching phrase")
            } }, confirmButton = { TextButton(onClick = { searchHelp = false }) { Text("Done") } })
    }
    if (collectionTargets != null && !collectionCreate && canActOnMedia() && collections != null) {
        AlertDialog(onDismissRequest = { collectionTargets = null }, title = { Text("Add to collection") },
            text = { Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                Text("References only. Original files are not copied or moved.", style = MaterialTheme.typography.bodySmall)
                TextButton(enabled = collections!!.size < MAX_COLLECTIONS, onClick = { collectionCreate = true }) { Text("New collection") }
                collections!!.forEach { value ->
                    GallerySettingRow(GalleryGlyph.Collection, value.title, "${value.members.size} references", onClick = { addToCollection(value.id) })
                }
            } }, confirmButton = { TextButton(onClick = { collectionTargets = null }) { Text("Cancel") } })
    }
    if ((collectionCreate || collectionRename != null) && foreground && collections != null) {
        val editing = collectionRename
        val valid = titleAvailable(collectionName.trim(), collections!!, editing)
        AlertDialog(onDismissRequest = { collectionCreate = false; collectionRename = null; collectionName = "" },
            title = { Text(if (editing == null) "New collection" else "Rename collection") },
            text = { Column {
                OutlinedTextField(collectionName, { collectionName = it.take(64) }, singleLine = true, label = { Text("Collection name") })
                Text("Organize existing photos and videos without copying them.", style = MaterialTheme.typography.bodySmall)
            } }, confirmButton = { TextButton(enabled = valid, onClick = {
                val existing = collections!!
                if (editing != null) {
                    if (saveCollections(existing.map { if (it.id == editing) it.copy(title = collectionName.trim()) else it })) collectionRename = null
                } else {
                    val created = newCollection(collectionName.trim(), existing)
                    val targets = collectionTargets
                    val complete = if (targets == null) created else {
                        val entries = exactMediaSelection(items, targets, MAX_COLLECTION_MEMBERS)
                        if (created != null && canActOnMedia() && entries != null && targets.none { it in hidden || it in archived })
                            addCollectionMembers(created, entries) else null
                    }
                    if (complete == null) error = "Collection or media selection is no longer available."
                    else if (saveCollections(existing + complete)) {
                        collectionCreate = false
                        if (targets != null) {
                            collectionTargets = null; selection = emptySet(); selectionMode = false
                        }
                    }
                }
                collectionName = ""
            }) { Text(if (editing == null) "Create" else "Save") } },
            dismissButton = { TextButton(onClick = { collectionCreate = false; collectionRename = null; collectionName = "" }) { Text("Cancel") } })
    }
    collectionDelete?.let { id ->
        val target = collections?.firstOrNull { it.id == id }
        if (target != null && foreground) AlertDialog(onDismissRequest = { collectionDelete = null },
            title = { Text("Delete collection?") }, text = { Text("Remove “${target.title}” and its local references? All original photos and videos stay unchanged.") },
            confirmButton = { TextButton(onClick = {
                if (saveCollections(collections!!.filterNot { it.id == id })) { collectionDelete = null; navigate("Collections") }
            }) { Text("Delete collection") } },
            dismissButton = { TextButton(onClick = { collectionDelete = null }) { Text("Cancel") } })
    }
    if (clearFavoritesConfirm && foreground && tab == "Settings") {
        AlertDialog(onDismissRequest = { clearFavoritesConfirm = false },
            title = { Text("Clear favorites?") },
            text = { Text("Remove all local favorite marks. Your photos and videos stay unchanged.") },
            confirmButton = { TextButton(onClick = {
                favorites = emptySet(); prefs.edit { remove("favorites") }; clearFavoritesConfirm = false
            }) { Text("Clear favorites") } },
            dismissButton = { TextButton(onClick = { clearFavoritesConfirm = false }) { Text("Cancel") } })
    }
    LaunchedEffect(tab, foreground) {
        if (tab != "Settings" || !foreground) { clearFavoritesConfirm = false; cornersOpen = false; appearanceChoice = null }
    }
    if (cornersOpen && tab == "Settings" && foreground) {
        AlertDialog(onDismissRequest = { cornersOpen = false },
            title = { Text("Photo corners") },
            text = {
                Column {
                    Text("Choose the thumbnail shape throughout Gallery. Original files are unchanged.")
                    PhotoCorners.entries.forEach { option ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                            photoCorners = option; prefs.edit { putString("photoCorners", option.name) }; cornersOpen = false
                        }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = photoCorners == option, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(option.label, Modifier.weight(1f))
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(option.radiusDp.dp)).background(MaterialTheme.colorScheme.primaryContainer))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { cornersOpen = false }) { Text("Done") } })
    }
    if (libraryChoice != null && foreground) {
        val grid = libraryChoice == "Grid size"
        val types = listOf(MediaFilter.All, MediaFilter.Photos, MediaFilter.Videos)
        val choices = if (grid) GridDensity.entries.map { it.name } else types.map { it.name }
        GalleryChoiceDialog(requireNotNull(libraryChoice), choices,
            if (grid) density.ordinal else types.indexOf(filter),
            onDismiss = { libraryChoice = null }, onSelect = { index ->
                if (grid) { density = GridDensity.entries[index]; prefs.edit { putString("density", density.name) } }
                else { filter = types[index] }
                libraryChoice = null
            })
    }
    if (appearanceChoice != null && tab == "Settings" && foreground) {
        val spacing = appearanceChoice == "Photo spacing"
        val choices = if (spacing) PhotoSpacing.entries.map { it.label } else TimelineOrder.entries.map { it.label }
        val selectedIndex = if (spacing) photoSpacing.ordinal else timelineOrder.ordinal
        AlertDialog(onDismissRequest = { appearanceChoice = null },
            title = { Text(requireNotNull(appearanceChoice)) },
            text = { Column {
                choices.forEachIndexed { index, label ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable {
                        if (spacing) {
                            photoSpacing = PhotoSpacing.entries[index]; prefs.edit { putString("photoSpacing", photoSpacing.name) }
                        } else {
                            timelineOrder = TimelineOrder.entries[index]; prefs.edit { putString("timelineOrder", timelineOrder.name) }
                        }
                        appearanceChoice = null
                    }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedIndex == index, onClick = null)
                        Spacer(Modifier.width(12.dp)); Text(label)
                    }
                }
            } },
            confirmButton = { TextButton(onClick = { appearanceChoice = null }) { Text("Done") } })
    }
    if (ready && foreground && !copyBusy && !albumTrashBusy) {
        val entry = visible.firstOrNull { it.uri == contextUri }
        if (entry != null) {
            val isHidden = entry.uri in hidden
            MediaContextSheet(entry, entry.uri in favorites, isHidden,
                onDismiss = { contextUri = null },
                onFavorite = { contextUri = null; favorite(entry.uri) },
                onHide = { setHidden(setOf(entry.uri), !isHidden) },
                onSelect = { contextUri = null; selectionMode = true; selection = setOf(entry.uri) },
                archiveLabel = if (entry.uri in archived) "Unarchive" else "Archive",
                onArchive = if (!isHidden) ({ setArchived(setOf(entry.uri), entry.uri !in archived) }) else null,
                onCollection = if (!isHidden && entry.uri !in archived) ({ contextUri = null; chooseCollection(setOf(entry.uri)) }) else null,
                onTags = if (!isHidden && entry.uri !in archived && tags != null) ({ contextUri = null; chooseTags(setOf(entry.uri)) }) else null,
                onDetails = { contextUri = null; contextDetailsUri = entry.uri },
                onShare = { contextUri = null; pendingShare = setOf(entry.uri) },
                onEdit = if (!entry.video && Build.VERSION.SDK_INT >= 29) ({ contextUri = null; editorUri = entry.uri }) else null,
                onCopy = if (Build.VERSION.SDK_INT >= 29) ({ contextUri = null; chooseAlbumCopy(setOf(entry.uri)) }) else null,
                onTrash = if (Build.VERSION.SDK_INT >= 30) ({ contextUri = null; moveToTrash(setOf(entry.uri)) }) else null)
        }
        visible.firstOrNull { it.uri == contextDetailsUri }?.let { detail ->
            AlertDialog(onDismissRequest = { contextDetailsUri = null }, title = { Text("Media details") },
                text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    (mediaDetailRows(detail) + if (detail.uri !in hidden && detail.uri !in archived) annotationFor(detail, annotations)?.let { listOf("Local rating" to (if (it.rating == 0) "Unrated" else "${it.rating} / 5"), "Local description" to it.description) }.orEmpty() else emptyList()).forEach { (label, value) ->
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                } }, confirmButton = { TextButton(onClick = { contextDetailsUri = null }) { Text("Close") } },
                dismissButton = { if (annotations != null && detail.uri !in hidden && detail.uri !in archived) TextButton(onClick = { contextDetailsUri = null; annotationTarget = detail }) { Text("Rating and description") } })
        }
    }
    batchHideTargets?.let { targets ->
        if (canActOnMedia()) {
            val unhide = tab == "Hidden media"
            AlertDialog(onDismissRequest = { batchHideTargets = null },
                title = { Text(if (unhide) "Unhide selected media?" else "Hide selected media?") },
                text = { Text("${targets.size} selected items. This changes visibility in Gallery only; original files are not moved or encrypted.") },
                confirmButton = { TextButton(onClick = {
                    batchHideTargets = null; setHidden(targets, !unhide)
                }) { Text(if (unhide) "Unhide" else "Hide in Gallery") } },
                dismissButton = { TextButton(onClick = { batchHideTargets = null }) { Text("Cancel") } })
        }
    }
    val viewerActive = current != null
    val canSearch = !viewerActive && !selectionMode && tab != "Trash" && tab != "Settings" && tab != "Library storage" && tab != "Collections" && tab != "Smart collections" && tab != "Tags" && (photos || videos)
    val canSelect = canActOnMedia() && !viewerActive && visible.isNotEmpty() && (tab in listOf("Photos", "Favorites", "Hidden media", "Archive", "Collection", "Smart collection", "Tag", "Saved collection") || (tab == "Albums" && album != null))
    val comparePair = remember(visible, selection, hidden, archived) { comparisonPair(visible, selection, hidden + archived) }
    comparison?.let { pair ->
        val valid = ready && foreground && !loading && pair.all { candidate -> items.any { it == candidate } && candidate.uri !in hidden && candidate.uri !in archived }
        if (valid) PhotoComparison(pair, onClose = { comparison = null })
        else SideEffect { comparison = null }
    }
    val canBack = viewerActive || selectionMode || album != null || searchOpen || tab in listOf("Trash", "Hidden media", "Archive", "Library storage", "Collections", "Collection", "Smart collections", "Smart collection", "Tags", "Tag", "Saved collection")
    BackHandler(canBack || tab == "Settings") { back() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (searchOpen && canSearch) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    GalleryIconButton(GalleryGlyph.Back, "Close search", onClick = ::back)
                    TextField(query, { query = it.take(MAX_SEARCH_LENGTH) }, singleLine = true,
                        isError = parsedSearch.error != null,
                        placeholder = { Text("Search media") },
                        modifier = Modifier.weight(1f),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
                    if (query.isNotEmpty()) GalleryIconButton(GalleryGlyph.Close, "Clear search", onClick = { query = "" })
                    else GalleryIconButton(GalleryGlyph.Info, "Search filters", onClick = { searchHelp = true })
                    if (canSelect) GalleryIconButton(GalleryGlyph.Select, "Select search results", onClick = { selectionMode = true; selection = emptySet() })
                }
            } else {
                Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 48.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (canBack) GalleryIconButton(GalleryGlyph.Back, "Back", onClick = ::back)
                    Column(Modifier.weight(1f).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(when {
                            selectionMode -> "${selection.size} selected"
                            current != null -> if (current.video) "Video" else "Photo"
                            tab == "Saved collection" && activeSavedRule != null -> activeSavedRule.title
                            tab == "Smart collection" && smartRule != null -> smartRule!!.title
                            tab == "Tag" && activeTag != null -> activeTag.title
                            tab == "Collection" && activeCollection != null -> activeCollection.title
                            albumTitle != null -> albumTitle
                            else -> tab
                        }, style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (current != null) Text(current.album, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

                    }
                    if (selectionMode) {
                        TextButton(enabled = canSelect && visible.size <= ALBUM_TRASH_LIMIT, onClick = {
                            val targets = visible.map { it.uri }.toSet()
                            selection = if (selection == targets) emptySet() else targets
                        }) { Text(if (selection.isNotEmpty() && visible.all { it.uri in selection }) "Deselect all" else "Select all") }
                        if (comparePair != null && canActOnMedia()) GalleryIconButton(GalleryGlyph.Duplicates, "Compare photos", onClick = { comparison = comparePair })
                        Box {
                            GalleryIconButton(GalleryGlyph.More, "Selection actions", enabled = canActOnMedia() && selection.isNotEmpty(), onClick = { selectionMenu = true })
                            DropdownMenu(expanded = selectionMenu, onDismissRequest = { selectionMenu = false }) {
                                val allFavorite = selection.all { it in favorites }
                                DropdownMenuItem(text = { Text(if (allFavorite) "Remove from favorites" else "Add to favorites") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Favorite) }, onClick = {
                                        selectionMenu = false; setFavorites(selection, !allFavorite)
                                    })
                                DropdownMenuItem(text = { Text(if (tab == "Hidden media") "Unhide in Gallery" else "Hide in Gallery") },
                                    leadingIcon = { GalleryIcon(if (tab == "Hidden media") GalleryGlyph.Show else GalleryGlyph.Hide) },
                                    onClick = { selectionMenu = false; batchHideTargets = selection.toSet() })
                                if (tab != "Hidden media") DropdownMenuItem(text = { Text(if (tab == "Archive") "Unarchive" else "Archive") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Archive) }, onClick = { selectionMenu = false; setArchived(selection, tab != "Archive") })
                                if (tab != "Hidden media" && tab != "Archive") DropdownMenuItem(text = { Text("Add to collection") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Collection) }, onClick = { selectionMenu = false; chooseCollection(selection) })
                                if (tab != "Hidden media" && tab != "Archive" && tags != null) DropdownMenuItem(text = { Text("Manage tags") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Edit) }, onClick = { selectionMenu = false; chooseTags(selection) })
                                if (tab == "Collection") {
                                    DropdownMenuItem(text = { Text("Remove from collection") }, onClick = { selectionMenu = false; removeFromActive(selection) })
                                    DropdownMenuItem(text = { Text("Set collection cover") }, enabled = selection.size == 1,
                                        onClick = { selectionMenu = false; selection.singleOrNull()?.let(::setActiveCover) })
                                }
                                if (comparePair != null) DropdownMenuItem(text = { Text("Compare photos") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Duplicates) }, onClick = {
                                        selectionMenu = false; comparison = comparePair
                                    })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Share originals") }, onClick = { selectionMenu = false; pendingShare = selection })
                                if (Build.VERSION.SDK_INT >= 29) DropdownMenuItem(text = { Text("Copy to album") }, onClick = {
                                    selectionMenu = false; chooseAlbumCopy(selection)
                                })
                                if (Build.VERSION.SDK_INT >= 30) DropdownMenuItem(text = { Text("Move to trash") }, onClick = {
                                    selectionMenu = false; moveToTrash(selection)
                                })
                            }
                        }
                    } else if (!viewerActive) {
                        if (canSelect) TextButton(onClick = { selectionMode = true; selection = emptySet() }) { Text("Select") }
                        if (canSearch) GalleryIconButton(GalleryGlyph.Search, "Search", onClick = { searchOpen = true })
                        if (tab != "Settings") Box {
                            GalleryIconButton(GalleryGlyph.More, "Library actions", onClick = { libraryMenu = true })
                            DropdownMenu(expanded = libraryMenu, onDismissRequest = { libraryMenu = false }) {
                                if (canSearch && (tab != "Albums" || album != null)) {
                                    Text(galleryItemCount(visible.size), style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                    if (tab != "Favorites")
                                        DropdownMenuItem(text = { Text("Media type") }, leadingIcon = { GalleryIcon(GalleryGlyph.Filters) },
                                            trailingIcon = { Text(filter.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                            onClick = { libraryMenu = false; libraryChoice = "Media type" })
                                    DropdownMenuItem(text = { Text("Grid size") }, leadingIcon = { GalleryIcon(GalleryGlyph.Grid) },
                                        trailingIcon = { Text(density.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                        onClick = { libraryMenu = false; libraryChoice = "Grid size" })
                                    HorizontalDivider()
                                }
                                DropdownMenuItem(text = { Text("Refresh") }, onClick = { libraryMenu = false; refresh() })
                                if (partial) DropdownMenuItem(text = { Text("Change selected media") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Shield) }, onClick = { libraryMenu = false; request.launch(activity.permissions()) })
                                if (Build.VERSION.SDK_INT >= 30 && tab != "Trash")
                                    DropdownMenuItem(text = { Text("Recently deleted") }, leadingIcon = { GalleryIcon(GalleryGlyph.Trash) }, onClick = { navigate("Trash") })
                                if (tab == "Albums" && album != null && Build.VERSION.SDK_INT >= 30) {
                                    val key = album
                                    DropdownMenuItem(text = { Text("Delete album…", color = if (albumTrashAvailable) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                                        enabled = albumTrashAvailable, onClick = { libraryMenu = false; key?.let(::requestAlbumTrash) })
                                    if (!fullLibraryAccess()) DropdownMenuItem(text = { Text("Full media access required for album deletion") }, enabled = false, onClick = {})
                                }
                                if (tab == "Collection" && activeCollection != null) {
                                    DropdownMenuItem(text = { Text("Rename collection") }, onClick = {
                                        libraryMenu = false; collectionName = activeCollection.title; collectionRename = activeCollection.id
                                    })
                                    DropdownMenuItem(text = { Text("Delete collection…") }, onClick = { libraryMenu = false; collectionDelete = activeCollection.id })
                                }
                                if (tab !in galleryDestinations)
                                    DropdownMenuItem(text = { Text("Settings") }, leadingIcon = { GalleryIcon(GalleryGlyph.Settings) }, onClick = { navigate("Settings") })
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (selectionMode && !viewerActive) {
                val enabled = canActOnMedia() && selection.isNotEmpty()
                val allFavorite = selection.isNotEmpty() && selection.all { it in favorites }
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column {
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            GalleryAction(GalleryGlyph.Favorite, if (allFavorite) "Unfavorite" else "Favorite", enabled, allFavorite) { setFavorites(selection, !allFavorite) }
                            if (tab != "Hidden media") GalleryAction(GalleryGlyph.Archive, if (tab == "Archive") "Unarchive" else "Archive", enabled) { setArchived(selection, tab != "Archive") }
                            GalleryAction(GalleryGlyph.Trash, "Delete", enabled && Build.VERSION.SDK_INT >= 30) { moveToTrash(selection) }
                            GalleryAction(GalleryGlyph.More, "More", enabled) { selectionMenu = true }
                        }
                    }
                }
            } else if (!viewerActive && !searchOpen && album == null && tab in galleryDestinations) {
                GalleryNavigation(tab, onNavigate = ::navigate)
            }
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(8.dp)) }
            if (privateShareBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Preparing private photo copy…")
            }
            if (albumTrashBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (copyBusy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Copying and verifying files… Originals stay unchanged.")
            }
            copyResult?.let { message ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { copyResult = null }) { Text("Dismiss") }
                }
            }
            if (current != null) {
                val index = visible.indexOfFirst { it.uri == current.uri }
                val previous: (() -> Unit)? = if (index > 0) ({ slideshow = false; opened = visible[index - 1].uri }) else null
                val next: (() -> Unit)? = if (index >= 0 && index < visible.lastIndex) ({ slideshow = false; opened = visible[index + 1].uri }) else null
                key(current.uri) { Viewer(current, foreground, Modifier.weight(1f), previous, next) }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (current.video) Arrangement.SpaceBetween else Arrangement.Center) {
                    if (current.video) GalleryIconButton(GalleryGlyph.Back, "Previous media", enabled = previous != null, onClick = { previous?.invoke() })
                    Text(if (index >= 0) "${index + 1} / ${visible.size}" else "", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (current.video) GalleryIconButton(GalleryGlyph.Next, "Next media", enabled = next != null, onClick = { next?.invoke() })
                }
                // Keep the viewing canvas primary; secondary commands live in an explicit menu.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically) {
                    if (slideshow) {
                        TextButton(onClick = { slideshow = false }) { Text("Stop slideshow") }
                    } else {
                        GalleryAction(GalleryGlyph.Share, "Share", enabled = !copyBusy, onClick = { pendingShare = setOf(current.uri) })
                        GalleryAction(GalleryGlyph.Favorite, if (current.uri in favorites) "Unfavorite" else "Favorite",
                            selected = current.uri in favorites, onClick = { favorite(current.uri) })
                        if (!current.video && Build.VERSION.SDK_INT >= 29)
                            GalleryAction(GalleryGlyph.Edit, "Edit", enabled = !copyBusy, onClick = { editorUri = current.uri })
                        Box {
                            GalleryAction(GalleryGlyph.More, "More", enabled = foreground && ready && !copyBusy, onClick = { viewerMenu = true })
                            DropdownMenu(expanded = viewerMenu && foreground && ready,
                                onDismissRequest = { viewerMenu = false }) {
                                DropdownMenuItem(text = { Text(if (current.uri in hidden) "Unhide in Gallery" else "Hide in Gallery") },
                                    leadingIcon = { GalleryIcon(if (current.uri in hidden) GalleryGlyph.Show else GalleryGlyph.Hide) }, onClick = {
                                        viewerMenu = false; slideshow = false; batchHideTargets = setOf(current.uri)
                                    })
                                if (current.uri !in hidden) DropdownMenuItem(text = { Text(if (current.uri in archived) "Unarchive" else "Archive") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Archive) }, onClick = { viewerMenu = false; setArchived(setOf(current.uri), current.uri !in archived) })
                                if (current.uri !in hidden && current.uri !in archived) DropdownMenuItem(text = { Text("Add to collection") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Collection) }, onClick = { viewerMenu = false; slideshow = false; chooseCollection(setOf(current.uri)) })
                                if (current.uri !in hidden && current.uri !in archived && tags != null) DropdownMenuItem(text = { Text("Manage tags") },
                                    leadingIcon = { GalleryIcon(GalleryGlyph.Edit) }, onClick = { viewerMenu = false; slideshow = false; chooseTags(setOf(current.uri)) })
                                if (tab == "Collection") {
                                    DropdownMenuItem(text = { Text("Set collection cover") }, onClick = { viewerMenu = false; setActiveCover(current.uri) })
                                    DropdownMenuItem(text = { Text("Remove from collection") }, onClick = { viewerMenu = false; removeFromActive(setOf(current.uri)) })
                                }
                                DropdownMenuItem(text = { Text("Media details") }, onClick = {
                                    viewerMenu = false; slideshow = false; viewerDetails = true
                                })
                                if (!current.video) {
                                    DropdownMenuItem(text = { Text("Start slideshow") },
                                        enabled = nextSlideshowPhoto(visible, current.uri) != null,
                                        onClick = { viewerMenu = false; slideshow = true })
                                    DropdownMenuItem(text = { Text("Slideshow interval: " + slideSeconds + "s") },
                                        onClick = {
                                            slideSeconds = when (slideSeconds) { 3 -> 5; 5 -> 10; else -> 3 }
                                        })
                                }
                                if (Build.VERSION.SDK_INT >= 29)
                                    DropdownMenuItem(text = { Text("Copy to album") }, onClick = {
                                        viewerMenu = false; chooseAlbumCopy(setOf(current.uri))
                                    })
                                if (Build.VERSION.SDK_INT >= 30)
                                    DropdownMenuItem(text = { Text("Move to trash") }, onClick = {
                                        viewerMenu = false; moveToTrash(setOf(current.uri))
                                    })
                            }
                        }
                    }
                }
            } else if (tab == "Trash") {
                Text("Restore items before Android removes them. No permanent-delete action.",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (trashError) Text("Trash is unavailable with the current permissions or media provider.")
                else if (!trashReady) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (trashEntries.isEmpty()) Text("No accessible trashed media.")
                else LazyColumn(Modifier.weight(1f)) {
                    items(trashEntries, key = { it.uri }) { entry ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Thumbnail(entry, Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)), foreground)
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(entry.album, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = { restore(entry) }) { Text("Restore") }
                        }
                        HorizontalDivider()
                    }
                }
            } else if (tab == "Tags") {
                TagBrowser(tags, if (ready && foreground && !loading) items else emptyList(), ready && foreground && !loading,
                    onOpen = { id -> navigate("Tag"); activeTagId = id })
            } else if (tab == "Smart collections") {
                SmartCollectionsScreen(if (ready && foreground && !loading) items else emptyList(), ready && foreground && !loading,
                    smartToday, savedRules, onOpen = { rule -> navigate("Smart collection"); smartRule = rule },
                    onOpenSaved = { id -> navigate("Saved collection"); savedRuleId = id },
                    onSaveRules = { next ->
                        if (foreground && savedRules != null && validSavedRules(next)) {
                            rulePrefs.edit { putStringSet("records", encodeSavedRules(next)) }
                            savedRules = next
                        }
                    })
            } else if (tab == "Collections") {
                CollectionLibraryScreen(collections, if (ready && foreground) items else emptyList(), photoCorners.radiusDp,
                    onCreate = { collectionName = ""; collectionCreate = true },
                    onOpen = { id -> navigate("Collection"); collectionId = id },
                    onRename = { value -> collectionName = value.title; collectionRename = value.id },
                    onDelete = { collectionDelete = it.id })
            } else if (tab == "Library storage") {
                LibraryStorageScreen(if (ready && foreground && !loading && error == null) items else emptyList(),
                    ready && foreground && !loading && error == null, fullLibraryAccess(), onOpen = { opened = it.uri })
            } else if (tab == "Settings") {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                    GallerySettingRow(GalleryGlyph.Grid, "Photo corners", photoCorners.label, onClick = { cornersOpen = true })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Spacing, "Photo spacing", photoSpacing.label, onClick = { appearanceChoice = "Photo spacing" })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Sort, "Timeline order", timelineOrder.label, onClick = { appearanceChoice = "Timeline order" })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Grid, "Grid size", density.name, onClick = { libraryChoice = "Grid size" })
                    HorizontalDivider()
                    Text("Organization", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    GallerySettingRow(GalleryGlyph.Edit, "Tags", "Browse locally tagged media", onClick = { navigate("Tags") })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Archive, "Archive", "Archived media, stored locally", onClick = { navigate("Archive") })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Hide, "Hidden media", "Hidden in Gallery only — not encrypted", onClick = { navigate("Hidden media") })
                    HorizontalDivider()
                    if (Build.VERSION.SDK_INT >= 30) {
                        GallerySettingRow(GalleryGlyph.Trash, "Recently deleted", "Review and restore trashed media", onClick = { navigate("Trash") })
                        HorizontalDivider()
                    }
                    Text("On this device", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                    Text("Local only. No account, network access or analytics. Sharing originals may include location metadata.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                    GallerySettingRow(GalleryGlyph.Shield, "Media access",
                        when { partial -> "Selected or mixed access"; photos || videos -> "Granted"; else -> "Not granted" },
                        onClick = { request.launch(activity.permissions()) })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Storage, "Library storage", "Media sizes and largest files",
                        enabled = ready && foreground && !loading && error == null && (photos || videos), onClick = { navigate("Library storage") })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Duplicates, "Exact duplicates", "Read-only local review",
                        enabled = ready && foreground && !copyBusy && items.isNotEmpty(), onClick = { duplicatesOpen = true })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.ClearFavorite, "Clear favorites", "Removes local favorites, not photos",
                        enabled = favorites.isNotEmpty(), opensDetail = false, onClick = { clearFavoritesConfirm = true })
                    HorizontalDivider()
                    GallerySettingRow(GalleryGlyph.Settings, "Android app settings", "Permissions and system controls",
                        onClick = { activity.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + activity.packageName).toUri())) })
                }
            } else if (!photos && !videos) {
                Box(Modifier.fillMaxSize().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GalleryIcon(GalleryGlyph.Photos, Modifier.size(56.dp), MaterialTheme.colorScheme.primary)
                        Text("Your photos stay yours", style = MaterialTheme.typography.headlineSmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text("Choose the photos and videos Gallery can see.", style = MaterialTheme.typography.bodyMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { request.launch(activity.permissions()) }) { Text("Choose media access") }
                        TextButton(onClick = { navigate("Settings") }) { Text("Privacy and permissions") }
                    }
                }
            } else {
                if (loading || !ready) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (tab == "Hidden media") Text("Hidden in Gallery only. Other apps may still show these files.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                if (tab == "Albums" && album == null) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        GallerySettingRow(GalleryGlyph.Collection, "Collections", "Your custom albums", onClick = { navigate("Collections") })
                    }
                    HorizontalDivider()
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        GallerySettingRow(GalleryGlyph.Grid, "Smart collections", "Automatic media groups", onClick = { navigate("Smart collections") })
                    }
                    HorizontalDivider()
                    val groups = remember(visible) { groupAlbums(visible) }
                    if (groups.isEmpty() && !loading && ready) GalleryEmpty("No albums", "Albums appear when media is available.", Modifier.weight(1f))
                    else LazyVerticalGrid(GridCells.Adaptive(144.dp), Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        items(groups, key = { it.key }) { group ->
                            Column(Modifier.clickable(onClickLabel = "Open album") { album = group.key; query = ""; searchOpen = false }) {
                                Thumbnail(group.entries.first(), Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(photoCorners.radiusDp.dp)), foreground)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f).padding(top = 5.dp)) {
                                        Text(group.title, style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(galleryItemCount(group.entries.size), style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (Build.VERSION.SDK_INT >= 30) {
                                        var menu by remember(group.key, revision, foreground) { mutableStateOf(false) }
                                        Box {
                                            GalleryIconButton(GalleryGlyph.More, "Album actions for " + group.title,
                                                enabled = ready && foreground && !copyBusy && !albumTrashBusy, onClick = { menu = true })
                                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                                DropdownMenuItem(text = { Text("Delete album…") }, enabled = albumTrashAvailable,
                                                    onClick = { menu = false; requestAlbumTrash(group.key) })
                                                if (!fullLibraryAccess()) DropdownMenuItem(text = { Text("Full media access required") },
                                                    enabled = false, onClick = {})
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (visible.isEmpty() && !loading && ready) {
                        if (parsedSearch.error != null) {
                            GalleryEmpty("Check search filters", parsedSearch.error ?: "Invalid search", Modifier.weight(1f), glyph = GalleryGlyph.Search)
                        } else if (tab == "Tag" && query.isBlank()) {
                            GalleryEmpty("No accessible tagged media", "Tag only appears for currently visible matching files. Add tags from media actions.", Modifier.weight(1f), glyph = GalleryGlyph.Edit)
                        } else if ((tab == "Smart collection" || tab == "Saved collection") && query.isBlank()) {
                            GalleryEmpty("No matching media", "Media matching this rule will appear automatically. Hidden and archived items are excluded.", Modifier.weight(1f))
                        } else if (tab == "Collection" && query.isBlank()) {
                            GalleryEmpty("No accessible collection media", "Add visible photos or videos using Add to collection. Hidden, archived or changed files are not shown.", Modifier.weight(1f), glyph = GalleryGlyph.Collection)
                        } else if (tab == "Archive" && query.isBlank()) {
                            GalleryEmpty("No archived media", "Select items and choose Archive to keep them out of the main library.", Modifier.weight(1f), glyph = GalleryGlyph.Archive)
                        } else if (tab == "Hidden media" && query.isBlank()) {
                            GalleryEmpty("No accessible hidden media", "Long-press an item and choose Hide in Gallery.", Modifier.weight(1f), glyph = GalleryGlyph.Hide)
                        } else if (tab == "Favorites" && query.isBlank()) {
                            GalleryEmpty("No favorites yet", "Open a photo and tap the star to keep it here.",
                                Modifier.weight(1f), glyph = GalleryGlyph.Favorite)
                        } else if (items.isEmpty() && query.isBlank()) {
                            GalleryEmpty("No media available", "Photos and videos you allow Gallery to access will appear here.",
                                Modifier.weight(1f))
                        } else GalleryEmpty("No matching media", "Try another filter or search.", Modifier.weight(1f))
                    }
                    val days = remember(filtered, timelineOrder) { orderedMediaDays(groupByDay(filtered, ZoneId.systemDefault()), timelineOrder) }
                    val gap = photoSpacing.gapDp.dp
                    if (days.isNotEmpty()) LazyVerticalGrid(GridCells.Adaptive(density.cellDp.dp), Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = gap, vertical = 1.dp),
                        verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        days.forEach { day ->
                            item(key = "day:" + day.day, span = { GridItemSpan(maxLineSpan) }) {
                                Text(galleryDayLabel(day.day),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 11.dp, top = 5.dp, bottom = 4.dp))
                            }
                        items(day.entries, key = { it.uri }) { entry ->
                            Box(Modifier.aspectRatio(1f)
                                .clip(RoundedCornerShape(photoCorners.radiusDp.dp))
                                .semantics { selected = entry.uri in selection }
                                .combinedClickable(onClick = { if (!selectionMode) opened = entry.uri else selectItem(entry.uri) },
                                    onLongClickLabel = "Media actions", onLongClick = {
                                        if (foreground && ready && !copyBusy && !albumTrashBusy) {
                                            if (!selectionMode) contextUri = entry.uri else selectItem(entry.uri)
                                        }
                                    })) {
                                Thumbnail(entry, Modifier.fillMaxSize(), foreground)
                                if (entry.video) Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp), shape = RoundedCornerShape(6.dp)) { Text("Video", Modifier.padding(4.dp), style = MaterialTheme.typography.labelSmall) }
                                if (selectionMode || entry.uri in favorites) Surface(Modifier.align(Alignment.TopEnd).padding(4.dp), shape = RoundedCornerShape(8.dp)) {
                                    if (selectionMode) Checkbox(checked = entry.uri in selection, onCheckedChange = null, modifier = Modifier.padding(4.dp).size(20.dp))
                                    else Icon(androidx.compose.ui.res.painterResource(R.drawable.gallery_nav_favorites_selected),
                                        contentDescription = "Favorite", modifier = Modifier.padding(5.dp).size(16.dp))
                                }
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Thumbnail(entry: MediaEntry, modifier: Modifier, active: Boolean = true) {
    val resolver = LocalContext.current.contentResolver
    // A changed entry or inactive surface cannot display a previous request's bitmap.
    var bitmap by remember(entry, active, resolver) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry, active, resolver) {
        if (!active) return@LaunchedEffect
        try {
            bitmap = thumbnailDecodeGate.run {
                mediaProviderCall { signal ->
                    val uri = entry.uri.toUri()
                    if (Build.VERSION.SDK_INT >= 29) resolver.loadThumbnail(uri, Size(320, 320), signal)
                    else if (!entry.video) decodeLegacy(resolver, uri, 320)
                    else null
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { bitmap = null }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), entry.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: GalleryIcon(if (entry.video) GalleryGlyph.Play else GalleryGlyph.Photos, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Viewer(entry: MediaEntry, foreground: Boolean, modifier: Modifier, previous: (() -> Unit)?, next: (() -> Unit)?, maxEdge: Int = 2048) {
    val context = LocalContext.current
    if (entry.video) {
        LocalVideoPlayer(entry, foreground, modifier)
    } else {
        var bitmap by remember(entry, foreground, maxEdge) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(entry, foreground, maxEdge) {
            if (!foreground) return@LaunchedEffect
            try {
                bitmap = withContext(Dispatchers.IO) {
                    val uri = entry.uri.toUri()
                    if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                        val max = maxOf(info.size.width, info.size.height)
                        if (max > maxEdge) decoder.setTargetSampleSize(((max.toLong() + maxEdge - 1) / maxEdge).toInt())
                    } else decodeLegacy(context.contentResolver, uri, maxEdge)
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (_: Exception) { bitmap = null }
        }
        var scale by remember(entry.uri) { mutableFloatStateOf(1f) }
        var offset by remember(entry.uri) { mutableStateOf(Offset.Zero) }
        var viewport by remember { mutableStateOf(IntSize.Zero) }
        val previousAction by rememberUpdatedState(previous)
        val nextAction by rememberUpdatedState(next)
        val gesture = Modifier.pointerInput(entry.uri, foreground) {
            if (!foreground) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startedZoomed = scale > 1.001f
                var multiple = false
                var dx = 0f
                var dy = 0f
                var canceled = down.isConsumed
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.any { it.isConsumed }) canceled = true
                    if (event.changes.count { it.pressed } > 1) multiple = true
                    if (!canceled) {
                        val pan = event.calculatePan()
                        if (multiple || startedZoomed || scale > 1.001f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                            val maxX = viewport.width * (scale - 1) / 2f
                            val maxY = viewport.height * (scale - 1) / 2f
                            offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
                            event.changes.filter { it.pressed }.forEach { it.consume() }
                        } else {
                            dx += pan.x; dy += pan.y
                            if (kotlin.math.abs(dx) > viewConfiguration.touchSlop) event.changes.filter { it.pressed }.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
                if (!canceled) when (swipeDirection(dx, dy, 72.dp.toPx(), startedZoomed, multiple)) {
                    -1 -> previousAction?.invoke()
                    1 -> nextAction?.invoke()
                    else -> Unit
                }
            }
        }
        Column(modifier.fillMaxWidth()) {
            GoreeCloudExpressiveTheme(darkTheme = true) {
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .onSizeChanged { viewport = it }.then(gesture).semantics {
                        customActions = listOfNotNull(
                            previous?.let { action -> CustomAccessibilityAction("Previous media") { action(); true } },
                            next?.let { action -> CustomAccessibilityAction("Next media") { action(); true } })
                    }, contentAlignment = Alignment.Center) {
                    bitmap?.let { Image(it.asImageBitmap(), entry.name,
                        Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                        contentScale = ContentScale.Fit) } ?: Text("Preview unavailable or loading", color = MaterialTheme.colorScheme.onBackground)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { scale = (scale * 1.5f).coerceAtMost(4f); offset = Offset.Zero }, enabled = scale < 4f) { Text("Zoom in") }
                TextButton(onClick = { scale = 1f; offset = Offset.Zero }, enabled = scale > 1f) { Text("Reset zoom") }
            }
        }
    }
}

private fun decodeLegacy(resolver: android.content.ContentResolver, uri: Uri, maxEdge: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val stream = resolver.openInputStream(uri) ?: return null
    stream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    return resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxEdge)
        })
    }
}
