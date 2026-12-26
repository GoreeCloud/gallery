// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Listens to the home screen. Each widget has its own class, because Android tells them apart by that. */
abstract class GalleryWidget : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val only = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS) ?: if (id != 0) intArrayOf(id) else null
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_DELETED -> { if (id != 0) Widgets.forget(app, id); return }
            AppWidgetManager.ACTION_APPWIDGET_DISABLED -> { Widgets.timers(app); return }
            Widgets.OPEN -> Widgets.open(app, id)
            Widgets.NEXT -> { Widgets.change(app, id) { it.copy(step = it.step + 1) }; if (Widgets.isOpen(app, id)) Widgets.open(app, id) }
        }
        val waiting = goAsync()
        Widgets.work.launch { try { Widgets.refresh(app, only) } finally { waiting.finish() } }
    }
}

class DayWidget : GalleryWidget()
class FrameWidget : GalleryWidget()
class FavoritesWidget : GalleryWidget()

/** Android starts this for a moment after photos were added, changed or removed, so a removed photo also leaves the home screen. */
class WidgetJob : JobService() {
    /** Watching goes on by planning the same job again. Android then ends this one by itself. */
    override fun onStartJob(job: JobParameters): Boolean {
        Widgets.work.launch { try { Widgets.refresh(applicationContext) } finally { Widgets.watch(applicationContext, again = true) } }
        return true
    }

    override fun onStopJob(job: JobParameters) = false
}

object Widgets {
    const val OPEN = "com.goreecloud.gallery.WIDGET_OPEN"
    const val NEXT = "com.goreecloud.gallery.WIDGET_NEXT"
    const val DRAW = "com.goreecloud.gallery.WIDGET_DRAW"
    private const val COVER = "com.goreecloud.gallery.WIDGET_COVER"
    private const val DAY = "com.goreecloud.gallery.WIDGET_DAY"
    const val SHOW = "com.goreecloud.gallery.SHOW"
    private const val ROUTE = "route"
    private const val JOB = 1
    private const val MINUTE = 60_000L
    /** The size that a home screen gives a widget when it says nothing. */
    val USUAL = SizeF(265f, 151f)

    val work = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val order = Mutex()

    fun provider(piece: Piece): Class<out GalleryWidget> = when (piece) {
        Piece.Day -> DayWidget::class.java
        Piece.Frame -> FrameWidget::class.java
        Piece.Favorites -> FavoritesWidget::class.java
    }

    fun pieceOf(context: Context, id: Int): Piece? {
        val name = AppWidgetManager.getInstance(context)?.getAppWidgetInfo(id)?.provider ?: return null
        return Piece.entries.firstOrNull { ComponentName(context, provider(it)) == name }
    }

    private fun ids(context: Context, piece: Piece): IntArray =
        AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, provider(piece))) ?: IntArray(0)

    private fun any(context: Context) = Piece.entries.any { ids(context, it).isNotEmpty() }

    // ---- What the person chose. It stays on this phone and is never part of a backup, because a new phone has new widgets.

    private fun saved(context: Context) = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun choice(context: Context, id: Int): WidgetChoice = saved(context).run {
        WidgetChoice(
            getBoolean("$id.covered", true), getBoolean("$id.hearts", false),
            if (contains("$id.album")) getLong("$id.album", 0) else null, getString("$id.name", "").orEmpty(), getInt("$id.step", 0),
        )
    }

    @Synchronized
    fun change(context: Context, id: Int, edit: (WidgetChoice) -> WidgetChoice) {
        val next = edit(choice(context, id))
        saved(context).edit {
            putBoolean("$id.covered", next.covered); putBoolean("$id.hearts", next.onlyFavorites)
            if (next.album != null) putLong("$id.album", next.album) else remove("$id.album")
            putString("$id.name", next.albumName); putInt("$id.step", next.step)
        }
    }

    /** A widget keeps its album when the album gets another name. */
    fun albumRenamed(context: Context, old: Long, new: Long, name: String) {
        ids(context, Piece.Frame).forEach { id -> if (choice(context, id).album == old) change(context, id) { it.copy(album = new, albumName = name) } }
        refreshSoon(context)
    }

    fun forget(context: Context, id: Int) = saved(context).edit { listOf("covered", "hearts", "album", "name", "step", "open").forEach { remove("$id.$it") } }

    // ---- Covering

    /** Shows the photos for a minute. */
    fun open(context: Context, id: Int) {
        val until = SystemClock.elapsedRealtime() + MINUTE
        saved(context).edit { putLong("$id.open", until) }
        val alarm = context.getSystemService(AlarmManager::class.java)
        runCatching { alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME, until, tell(context, pieceOf(context, id) ?: return, COVER, id)) }
    }

    /** The clock starts again after a restart, so a time far ahead means that it is an old one. */
    fun isOpen(context: Context, id: Int): Boolean = saved(context).getLong("$id.open", 0) - SystemClock.elapsedRealtime() in 1..MINUTE

    // ---- Keeping them up to date

    fun refreshSoon(context: Context) { val app = context.applicationContext; if (any(app)) work.launch { refresh(app, fresh = true) } }

    /** Forgets what was read, because dates were found inside photos. */
    fun readAgain() { kept = null }

    suspend fun refresh(context: Context, only: IntArray? = null, fresh: Boolean = false) = order.withLock {
        val manager = AppWidgetManager.getInstance(context) ?: return@withLock
        if (fresh) kept = null
        for (piece in Piece.entries) for (id in ids(context, piece)) {
            if (only != null && id !in only) continue
            val mine = choice(context, id)
            val options = manager.getAppWidgetOptions(id)
            runCatching { manager.updateAppWidget(id, views(context, piece, mine, id, sizes(options), !mine.covered || isOpen(context, id))) }
                .onFailure { runCatching { manager.updateAppWidget(id, trouble(context, piece, id, sizes(options).first())) } }
        }
        timers(context)
        if (ids(context, Piece.Day).isNotEmpty()) findDates(context)
    }

    private var dating: Job? = null

    /** Copied photos can have their date only inside. Without looking there, On This Day would miss them. */
    private fun findDates(context: Context) {
        if (dating?.isActive == true) return
        val library = (context.applicationContext as GalleryApp).library
        dating = work.launch { var news = false; library.findDates(items(context, library)) { news = true }; if (news) { kept = null; dating = null; refresh(context) } }
    }

    /** A new day brings new photos. Changed photos do too. */
    fun timers(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java)
        val midnight = tell(context, Piece.Day, DAY, 0)
        if (!any(context)) { alarm.cancel(midnight); context.getSystemService(JobScheduler::class.java).cancel(JOB); return }
        val next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5000
        // It does not wake the phone. It comes when the phone wakes up for something else.
        alarm.set(AlarmManager.RTC, next, midnight)
        watch(context)
    }

    fun watch(context: Context, again: Boolean = false) {
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (!any(context) || (!again && jobs.getPendingJob(JOB) != null)) return
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        jobs.schedule(
            JobInfo.Builder(JOB, ComponentName(context, WidgetJob::class.java))
                .addTriggerContentUri(JobInfo.TriggerContentUri(uri, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(3000).setTriggerContentMaxDelay(30_000).build(),
        )
    }

    // ---- What to show

    private class Kept(val sign: String, val items: SoftReference<List<Media>>)
    @Volatile private var kept: Kept? = null

    /** Reads Android's list again only when something in it changed. */
    private suspend fun items(context: Context, library: Library): List<Media> {
        val sign = library.access().name + runCatching { MediaStore.getExternalVolumeNames(context).sorted().joinToString { it + MediaStore.getGeneration(context, it) } }.getOrDefault(SystemClock.elapsedRealtime().toString())
        kept?.takeIf { it.sign == sign }?.items?.get()?.let { return it }
        return library.read().also { kept = Kept(sign, SoftReference(it)) }
    }

    private sealed interface Scene {
        class Note(val words: (Boolean) -> String, val icon: Int, val tap: PendingIntent) : Scene
        class Day(val year: Year, val photo: android.graphics.Bitmap, val more: Boolean, val route: String) : Scene
        class Frame(val item: Media, val photo: android.graphics.Bitmap, val name: String, val more: Boolean, val route: String) : Scene
        class Hearts(val items: List<Media>, val all: Int) : Scene
    }

    /** The finished widget for each size that the home screen may use. */
    suspend fun views(context: Context, piece: Piece, mine: WidgetChoice, id: Int, sizes: List<SizeF>, open: Boolean): RemoteViews = withContext(Dispatchers.IO) {
        val screen = context.resources.displayMetrics
        // Android refuses a widget whose pictures together are larger than one and a half screens.
        val area = sizes.sumOf { it.width.toDouble() * it.height } * screen.density * screen.density
        val scale = screen.density * kotlin.math.sqrt((.9 * screen.widthPixels * screen.heightPixels / area).coerceAtMost(1.0)).toFloat()
        val pictures = WidgetPictures(context, scale)
        val scene = scene(context, piece, mine, id, open, pictures)
        together(sizes.associateWith { draw(context, piece, scene, id, it, pictures) })
    }

    private fun together(made: Map<SizeF, RemoteViews>): RemoteViews = when {
        made.size == 1 -> made.values.first()
        Build.VERSION.SDK_INT >= 31 -> RemoteViews(made)
        // Before Android 12 there is one for a phone on its side and one for a phone held upright.
        else -> made.entries.sortedBy { it.key.width }.let { RemoteViews(it.last().value, it.first().value) }
    }

    fun sizes(options: Bundle): List<SizeF> {
        @Suppress("DEPRECATION")
        val exact = if (Build.VERSION.SDK_INT >= 31) options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty() else emptyList()
        fun side(name: String) = options.getInt(name, 0).toFloat()
        val guess = listOf(
            SizeF(side(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), side(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
            SizeF(side(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), side(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
        )
        return (exact.ifEmpty { guess }).filter { it.width >= 40 && it.height >= 40 }.distinct().take(4).ifEmpty { listOf(USUAL) }
    }

    private suspend fun scene(context: Context, piece: Piece, mine: WidgetChoice, id: Int, open: Boolean, pictures: WidgetPictures): Scene {
        val gallery = context.applicationContext as GalleryApp
        fun note(icon: Int, tap: PendingIntent, words: (Boolean) -> String) = Scene.Note(words, icon, tap)
        if (gallery.library.access() == Access.None) return note(R.drawable.w_photo, show(context, id, 0, "")) { Say.noAccess(it) }
        val choices = withContext(Dispatchers.Main) { gallery.choices.now }
        // An archived album stays out of every widget.
        val all = items(context, gallery.library).filter { it.folder !in choices.archived }
        val today = LocalDate.now(); val zone = ZoneId.systemDefault()
        val reveal = tell(context, piece, OPEN, id)
        when (piece) {
            Piece.Day -> {
                val from = all.filter { !it.video && if (mine.onlyFavorites) it.mark in choices.favorites else it.folder !in choices.hiddenAlbums }
                val years = onThisDay(from, choices.favorites, today, zone)
                if (years.isEmpty()) return note(0, show(context, id, 0, "")) { Say.noDay(it) }
                if (!open) return note(R.drawable.w_lock, reveal) { Say.cover(piece, years.sumOf { y -> y.photos.size }, "", it) }
                val year = yearFor(years, mine.step)!!
                for (item in (listOf(year.cover) + year.photos).distinct().take(5)) {
                    val photo = pictures.photo(item) ?: continue
                    return Scene.Day(year, photo, years.size > 1, "view|${if (mine.onlyFavorites) "dayhearts" else "day"}|${item.id}|p")
                }
            }
            Piece.Frame -> {
                val from = all.filter { !it.video && it.albumId == mine.album }
                if (from.isEmpty()) return note(R.drawable.w_album, choose(context, id)) { Say.noAlbum(it, mine.album != null) }
                val name = from.first().album
                if (!open) return note(R.drawable.w_lock, reveal) { Say.cover(piece, from.size, name, it) }
                for (more in 0 until minOf(5, from.size)) {
                    val item = photoFor(from, today, mine.step + more)!!
                    val photo = pictures.photo(item) ?: continue
                    return Scene.Frame(item, photo, name, from.size > 1, "view|album:${mine.album}|${item.id}|p")
                }
            }
            Piece.Favorites -> {
                val from = heartsFirst(all, choices.favorites)
                if (from.isEmpty()) return note(R.drawable.w_heart, show(context, id, 0, "")) { Say.noHearts(it) }
                if (!open) return note(R.drawable.w_lock, reveal) { Say.cover(piece, from.size, "", it) }
                val good = from.asSequence().take(12).filter { pictures.photo(it) != null }.take(6).toList()
                if (good.isNotEmpty()) return Scene.Hearts(good, from.size)
            }
        }
        return note(R.drawable.w_photo, tell(context, piece, NEXT, id)) { Say.trouble(it) }
    }

    private fun trouble(context: Context, piece: Piece, id: Int, size: SizeF): RemoteViews =
        draw(context, piece, Scene.Note({ Say.trouble(it) }, R.drawable.w_photo, tell(context, piece, NEXT, id)), id, size, WidgetPictures(context, 1f))

    // ---- Taps

    private fun tell(context: Context, piece: Piece, action: String, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id, Intent(context, provider(piece)).setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Opens Gallery, at one photo when there is a [route]. */
    private fun show(context: Context, id: Int, place: Int, route: String): PendingIntent = PendingIntent.getActivity(
        context, id * 16 + place, Intent(context, MainActivity::class.java).setAction(SHOW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(ROUTE, route), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun choose(context: Context, id: Int): PendingIntent = PendingIntent.getActivity(
        context, id, Intent(context, WidgetActivity::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Other apps can start Gallery too, so only pages that a widget really uses are accepted. */
    fun routeIn(intent: Intent?): String? =
        intent?.takeIf { it.action == SHOW }?.getStringExtra(ROUTE)?.takeIf { ALLOWED.matches(it) }

    private val ALLOWED = Regex("""view\|(day|dayhearts|hearts|album:-?\d{1,19})\|\d{1,19}\|p|album\|favorites""")

    // ---- Drawing

    private fun draw(context: Context, piece: Piece, scene: Scene, id: Int, size: SizeF, pictures: WidgetPictures): RemoteViews {
        val w = size.width; val h = size.height
        val form = Form.of(w, h)
        val letters = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, context.resources.displayMetrics) / context.resources.displayMetrics.density / 14
        val tight = form == Form.Small || letters > 1.3f
        fun RemoteViews.size(view: Int, dp: Float) = setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_DIP, dp)
        fun RemoteViews.pill(words: String, icon: Int) {
            // A small widget has room for the words only.
            val lead = icon != 0 && form != Form.Small
            setViewVisibility(R.id.pill, View.VISIBLE)
            val text = if (form == Form.Small && letters > 1.3f) twoLines(words) else words
            setTextViewText(R.id.pill_words, text); size(R.id.pill_words, minOf(14 * letters, (w - if (lead) 74 else 50) / (longest(text) * .54f)).coerceAtLeast(12f))
            if (lead) setImageViewResource(R.id.pill_icon, icon)
            setViewVisibility(R.id.pill_icon, if (lead) View.VISIBLE else View.GONE)
        }
        fun RemoteViews.tap(view: Int, what: PendingIntent, words: String) { setOnClickPendingIntent(view, what); setContentDescription(view, words) }
        val root = android.R.id.background
        val title = when (piece) { Piece.Day -> "On This Day"; Piece.Frame -> "Album Frame"; Piece.Favorites -> "Favorites" }
        /** The home screen keeps the parts of the last picture when the layout is the same. So every part that can be hidden is hidden first. */
        fun page(layout: Int) = RemoteViews(context.packageName, layout).apply {
            when (layout) {
                R.layout.widget_panes -> listOf(R.id.words, R.id.pill)
                R.layout.widget_card -> listOf(R.id.pill, R.id.chip_space, R.id.corner, R.id.heart)
                else -> emptyList()
            }.forEach { setViewVisibility(it, View.GONE) }
        }

        return when (scene) {
            is Scene.Note -> {
                val words = scene.words(tight)
                if (piece == Piece.Day) page(R.layout.widget_panes).apply {
                    setImageViewBitmap(R.id.picture, if (form == Form.Small) pictures.single(null, w, h, 26f) else pictures.panes(null, w, h, form == Form.Tall))
                    pill(words, scene.icon); tap(root, scene.tap, "$title. ${scene.words(false)}")
                } else page(R.layout.widget_card).apply {
                    setImageViewBitmap(R.id.picture, pictures.single(null, w - 16, h - 16, 20f))
                    pill(words, scene.icon); tap(root, scene.tap, "$title. ${scene.words(false)}")
                }
            }

            is Scene.Day -> {
                val year = scene.year
                val ago = agoText(year.ago)
                val spoken = "$title, photo from ${ago.lowercase()}, ${dateOf(year.cover)}"
                val more = scene.more && form == Form.Tall
                if (form == Form.Tall) page(R.layout.widget_day_tall).apply {
                    val grow = letters.coerceAtMost(1.6f)
                    setImageViewBitmap(R.id.picture, pictures.panes(scene.photo, w, h - 12 - maxOf(74f, 28 + 36.5f * grow), true))
                    setTextViewText(R.id.words, ago); size(R.id.words, 17 * grow)
                    setTextViewText(R.id.detail, countText(year.photos.size, "photo") + (year.photos.takeIf { !tight }.orEmpty().map { it.album }.distinct().singleOrNull()?.let { ", $it" } ?: "")); size(R.id.detail, 14 * grow)
                    setViewVisibility(R.id.next, if (more) View.VISIBLE else View.GONE)
                    if (more) tap(R.id.next, tell(context, piece, NEXT, id), "Another year")
                    tap(root, show(context, id, 0, scene.route), spoken)
                } else page(R.layout.widget_panes).apply {
                    // Very large letters do not fit in a frame. They get a line of their own.
                    val own = letters > 1.3f && form == Form.Wide
                    val text = if (form == Form.Small && letters <= 1.3f) ago else twoLines(ago)
                    val letter = minOf(17 * letters, (if (form == Form.Small) w - 24 else (w - 16) / 3 - 16) / (longest(text) * .52f))
                    val space = letter * 1.2f * text.lines().size
                    setImageViewBitmap(R.id.picture, if (form == Form.Small) pictures.single(scene.photo, w, h, 26f, space) else pictures.panes(scene.photo, w, h, false, if (own) 0f else space))
                    if (own) pill(ago, 0) else {
                        setViewVisibility(R.id.words, View.VISIBLE)
                        // The frames at the sides end above the edge of the widget.
                        setViewPadding(R.id.words_space, 0, 0, 0, if (form == Form.Small) 0 else (h * .07f * context.resources.displayMetrics.density).toInt())
                        setTextViewText(R.id.words, text); size(R.id.words, letter)
                    }
                    tap(root, show(context, id, 0, scene.route), spoken)
                }
            }

            is Scene.Frame -> page(R.layout.widget_card).apply {
                val more = scene.more && form != Form.Small
                setImageViewBitmap(R.id.picture, pictures.single(scene.photo, w - 16, h - 16, 20f))
                setViewVisibility(R.id.chip_space, View.VISIBLE)
                val side = (16 * context.resources.displayMetrics.density).toInt()
                setViewPadding(R.id.chip_space, side, 0, if (more) side * 76 / 16 else side, side)
                setTextViewText(R.id.chip, scene.name); size(R.id.chip, 14 * if (form == Form.Small) letters.coerceAtMost(1.3f) else letters)
                setViewVisibility(R.id.corner, if (more) View.VISIBLE else View.GONE)
                if (more) tap(R.id.next, tell(context, piece, NEXT, id), "Next photo")
                tap(root, show(context, id, 0, scene.route), "$title, ${scene.name}, ${dateOf(scene.item)}")
            }

            is Scene.Hearts -> {
                val count = tileCount(form, scene.items.size)
                fun open(at: Int) = show(context, id, at + 1, "view|hearts|${scene.items[at].id}|p")
                fun words(at: Int) = "Favorite photo, ${dateOf(scene.items[at])}"
                if (count == 1 && form != Form.Tall) page(R.layout.widget_card).apply {
                    setImageViewBitmap(R.id.picture, pictures.single(pictures.photo(scene.items[0]), w - 16, h - 16, 20f))
                    setViewVisibility(R.id.heart, View.VISIBLE)
                    tap(root, open(0), words(0))
                } else page(
                    when (form to count) {
                        Form.Tall to 1 -> R.layout.widget_hearts_tall_1
                        Form.Tall to 2 -> R.layout.widget_hearts_tall_2
                        Form.Tall to 3 -> R.layout.widget_hearts_tall_3
                        Form.Tall to 6 -> R.layout.widget_hearts_tall_6
                        Form.Wide to 2 -> R.layout.widget_hearts_wide_2
                        Form.Wide to 3 -> R.layout.widget_hearts_wide_3
                        else -> R.layout.widget_hearts_wide_5
                    },
                ).apply {
                    val grow = letters.coerceAtMost(1.6f)
                    val foot = if (form == Form.Tall) 53f else 8f
                    WidgetPictures.tiles(form, count, w - 16, h - 8 - foot).forEachIndexed { i, tile ->
                        val view = TILES[i]
                        setImageViewBitmap(view, pictures.single(pictures.photo(scene.items[i]), tile.width, tile.height, if (i == 0) 20f else if (form == Form.Tall) 16f else 14f))
                        tap(view, open(i), words(i))
                    }
                    if (form == Form.Tall) {
                        size(R.id.words, 16 * grow); size(R.id.detail, 14 * grow)
                        setTextViewText(R.id.detail, "%,d".format(scene.all))
                        tap(R.id.foot, show(context, id, 0, "album|favorites"), "All favorites, " + countText(scene.all, "photo"))
                    }
                }
            }
        }
    }

    /** "3 years ago" becomes "3 years" and "ago". */
    private fun twoLines(words: String) = words.lastIndexOf(' ').let { if (it < 0) words else words.take(it) + "\n" + words.drop(it + 1) }
    private fun longest(words: String) = words.lines().maxOf { it.length }

    private val TILES = intArrayOf(R.id.tile1, R.id.tile2, R.id.tile3, R.id.tile4, R.id.tile5, R.id.tile6)

    private fun dateOf(item: Media): String = dayOf(item.taken, ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))
}
