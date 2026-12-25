// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.min
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

val Violet = Color(0xFF5146C8)
val DeepViolet = Color(0xFF30266F)
val PaleViolet = Color(0xFFE8E5FF)

/** Three steps: permission, albums, and a few choices. */
@Composable
fun Setup(vm: Model, askAccess: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(1) }
    var hidden by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var tips by rememberSaveable { mutableStateOf(true) }
    var videos by rememberSaveable { mutableStateOf(vm.choices.videosInPhotos) }
    var hide by rememberSaveable { mutableStateOf(vm.screenshots.choices.hideFromRecents) }
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(vm.access, asked) { if (asked && vm.access != Access.None && step == 1) step = 2 }
    LaunchedEffect(vm.loaded) { if (vm.loaded && hidden == null) hidden = startHidden(vm.albums).toList() }

    Box(Modifier.fillMaxSize().background(Violet)) {
        when (step) {
            1 -> {
                val allow = { asked = true; if (vm.access == Access.None) askAccess() else step = 2 }
                // Android offers to choose only some photos in its own question. After a no, setup goes on without photos.
                if (Library.someAllowed && !asked) Welcome(allow, "Choose only some photos", allow) else Welcome(allow, "Not now") { step = 2 }
            }
            2 -> StepPage(2, "Which albums belong in Photos?", "The others stay in Albums. Nothing is moved or deleted.", "Continue", { step = 3 }, { step = 1; asked = false }) {
                val off = hidden.orEmpty()
                if (vm.albums.isEmpty()) Text(
                    if (vm.access == Access.None) "Gallery can’t see any albums yet. You can choose them later in Settings." else "There are no albums yet.",
                    color = Color.White, fontSize = 17.sp, lineHeight = 25.sp,
                )
                vm.albums.forEach { album ->
                    val folder = album.cover.folder
                    Pick(album.name, countText(album.count, "item"), folder !in off, { on -> hidden = if (on) off - folder else off + folder }) {
                        AsyncImage(Thumb(album.cover), null, Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                    }
                }
            }
            else -> StepPage(3, "Make it yours", "All of this is optional, and you can change it in Settings.", "Open my photos", {
                vm.screenshots.hideFromRecents(hide)
                vm.store.change { it.copy(setupDone = true, tip = if (tips) 1 else 0, videosInPhotos = videos, hiddenAlbums = hidden.orEmpty().toSet()) }
            }, { step = 2 }) {
                Pick("Show videos in Photos too", "They also stay in Videos", videos, { videos = it }) { Badge(Glyphs.Video) }
                Pick("Show me three short tips", "Search, dates and selecting", tips, { tips = it }) { Badge(Glyphs.Tip) }
                if (vm.screenshots.canHideFromRecents) Pick("Hide from recent apps", "Covers the preview of your photos", hide, { hide = it }) { Badge(Glyphs.Lock) }
            }
        }
    }
}

@Composable
private fun Badge(icon: ImageVector) = Box(Modifier.size(58.dp).clip(RoundedCornerShape(16.dp)).background(DeepViolet), Alignment.Center) {
    Icon(icon, null, Modifier.size(26.dp), Color.White)
}

@Composable
private fun Pick(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit, picture: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 76.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        picture()
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = Strong)
            Text(detail, Modifier.padding(top = 2.dp), PaleViolet, fontSize = 15.sp, lineHeight = 20.sp)
        }
        Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = DeepViolet, checkmarkColor = Color.White, uncheckedColor = Color.White))
    }
}

@Composable
private fun WhiteButton(label: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(Color.White).clickable(role = Role.Button, onClick = onClick).padding(14.dp),
    Alignment.Center,
) { Text(label, color = DeepViolet, fontSize = 17.sp, fontWeight = Strong, textAlign = TextAlign.Center) }

@Composable
private fun StepPage(step: Int, title: String, text: String, next: String, onNext: () -> Unit, onBack: () -> Unit, content: @Composable () -> Unit) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                StepMark(step, Color.White, Color.White.copy(alpha = .3f), "Step $step of 3")
                Text("Step $step of 3", color = PaleViolet, fontSize = 15.sp)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text(title, Modifier.padding(top = 26.dp).semantics { heading() }, Color.White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.8).sp)
                Text(text, Modifier.padding(top = 12.dp, bottom = 18.dp), PaleViolet, fontSize = 17.sp, lineHeight = 25.sp)
                content()
                Spacer(Modifier.height(12.dp))
            }
            WhiteButton(next, onNext)
            WordButton("Back", onBack, Modifier.fillMaxWidth(), Color.White)
        }
    }
}

@Composable
private fun Welcome(onAllow: () -> Unit, second: String, onSecond: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds(), Alignment.Center) { Artwork() }
        Column(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 560.dp).navigationBarsPadding().padding(start = 28.dp, end = 28.dp, bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                Image(painterResource(R.drawable.app_icon), "GoreeCloud Gallery", Modifier.offset(y = (-24).dp).background(Violet, RoundedCornerShape(26.dp)).padding(4.dp).size(80.dp))
                StepMark(1, Color.White, Color.White.copy(alpha = .3f), "Step 1 of 3")
            }
            Text("Every photo.\nOnly on your phone.", Modifier.semantics { heading() }, Color.White, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.9).sp)
            Text("Gallery needs your permission to show your photos and videos. It has no internet access, so it can’t send them anywhere.", Modifier.padding(top = 14.dp, bottom = 24.dp), PaleViolet, fontSize = 17.sp, lineHeight = 26.sp)
            WhiteButton("Show my photos", onAllow)
            WordButton(second, onSecond, Modifier.fillMaxWidth(), Color.White)
        }
    }
}

/** Made-up pictures, drawn for Gallery. */
@Composable
private fun Artwork() {
    val shape = RoundedCornerShape(26.dp)
    @Composable fun one(id: Int, tall: Boolean) = Image(painterResource(id), null, Modifier.fillMaxWidth().height(if (tall) 234.dp else 112.dp).clip(shape), contentScale = ContentScale.Crop)
    Row(Modifier.requiredWidth(560.dp).rotate(-5f), Arrangement.spacedBy(10.dp)) {
        val columns = listOf(
            listOf(R.drawable.welcome_peaks to true, R.drawable.welcome_dog to true),
            listOf(R.drawable.welcome_cake to false, R.drawable.welcome_lake to true, R.drawable.welcome_beach to false),
            listOf(R.drawable.welcome_sea to true, R.drawable.welcome_forest to true),
        )
        columns.forEach { all -> Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) { all.forEach { (id, tall) -> one(id, tall) } } }
    }
}

/** One of three short tips, shown over the real page. A ring and an arrow show what it is about. */
@Composable
fun TipCard(step: Int, spots: Spots, onNext: () -> Unit, onStop: () -> Unit) {
    val (title, text) = when (step) {
        1 -> "Search starts here" to "This bar stays at the top. Type a name, a date or an album, on any page."
        2 -> "Drag to any month" to "Pull this handle down and the date follows your finger."
        else -> "Hold to select" to "Press and hold one photo, then slide over the others to pick them too."
    }
    val spot = when (step) { 1 -> spots.search; 2 -> spots.handle; else -> spots.photo }
    val shade = Color.Black.copy(alpha = .62f)
    BoxWithConstraints(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Next", onClick = onNext).drawWithCache {
            val space = 5.dp.toPx(); val line = 3.dp.toPx()
            val ring = spot?.inflate(space)
            val corner = CornerRadius(if (step == 3) 28.dp.toPx() else (ring?.height ?: 0f) / 2)
            val hole = Path().apply { if (ring != null) addRoundRect(RoundRect(ring, corner)) }
            onDrawBehind {
                clipPath(hole, ClipOp.Difference) { drawRect(shade) }
                if (ring != null) drawRoundRect(Color.White, ring.topLeft, ring.size, corner, Stroke(line))
            }
        },
    ) {
        val density = LocalDensity.current
        val below = with(density) { (spot?.bottom ?: 200f).toDp() } + 26.dp
        // A large first photo leaves little room, so the card lies over its lower part.
        val top = min(below, maxHeight - 330.dp)
        val middle = with(density) { spot?.center?.x?.toDp() } ?: (maxWidth / 2)
        val width = min(318.dp, maxWidth - 40.dp)
        val left = (middle - width / 2).coerceIn(20.dp, maxWidth - width - 20.dp)
        val color = Paint.brand
        if (top == below && spot != null) Box(Modifier.offset(if (step == 1) 60.dp else middle - 11.dp, top - 9.dp).size(22.dp).rotate(45f).clip(RoundedCornerShape(5.dp)).background(color))
        Column(Modifier.offset(left, top).width(width).clip(RoundedCornerShape(26.dp)).background(color).padding(start = 22.dp, end = 14.dp, top = 20.dp, bottom = 10.dp)) {
            StepMark(step, Paint.onBrand, Paint.onBrand.copy(alpha = .3f), "Tip $step of 3")
            Text(title, Modifier.padding(top = 12.dp).semantics { heading() }, Paint.onBrand, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(text, Modifier.padding(top = 6.dp, bottom = 6.dp), Paint.onBrand, fontSize = 16.sp, lineHeight = 23.sp)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                if (step < 3) WordButton("Skip tips", onStop, Modifier.offset(x = (-8).dp), Paint.onBrand) else Spacer(Modifier.size(1.dp))
                WordButton(if (step < 3) "Next" else "Done", onNext, color = Paint.onBrand)
            }
        }
    }
}
