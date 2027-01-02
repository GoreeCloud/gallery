// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goreecloud.ui.material3.GoreeAccent
import com.goreecloud.ui.material3.GoreeCloudExpressiveTheme
import com.goreecloud.ui.material3.GoreeCloudTheme

val Strong = FontWeight(650)

@Composable
fun isDark(look: Look): Boolean = when (look) {
    Look.Phone -> isSystemInDarkTheme()
    Look.Light -> false
    Look.Dark -> true
}

@Composable
fun GalleryTheme(dark: Boolean, content: @Composable () -> Unit) =
    GoreeCloudExpressiveTheme(darkTheme = dark, accent = GoreeAccent.Iris) {
        // The drawings use the natural spacing of the font.
        fun TextStyle.even() = copy(letterSpacing = 0.sp)
        val type = MaterialTheme.typography
        MaterialTheme(typography = type.copy(bodyLarge = type.bodyLarge.even(), bodyMedium = type.bodyMedium.even(), bodySmall = type.bodySmall.even(), labelLarge = type.labelLarge.even())) {
            ProvideTextStyle(TextStyle(letterSpacing = 0.sp), content)
        }
    }

object Paint {
    val canvas @Composable get() = MaterialTheme.colorScheme.background
    val bar @Composable get() = if (MaterialTheme.colorScheme.background.luminance() < .5f) GoreeCloudTheme.colors.tonalSurface else MaterialTheme.colorScheme.surface
    val sheet @Composable get() = MaterialTheme.colorScheme.surface
    val text @Composable get() = MaterialTheme.colorScheme.onBackground
    val soft @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val line @Composable get() = MaterialTheme.colorScheme.outlineVariant
    val brand @Composable get() = MaterialTheme.colorScheme.primary
    val onBrand @Composable get() = MaterialTheme.colorScheme.onPrimary
    val tint @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onTint @Composable get() = MaterialTheme.colorScheme.onPrimaryContainer
    val danger @Composable get() = MaterialTheme.colorScheme.error
    val onDanger @Composable get() = MaterialTheme.colorScheme.onError
}

/** The space bar does what holding a finger does. */
fun Modifier.onSpace(act: (() -> Unit)?): Modifier = if (act == null) this else onPreviewKeyEvent { e ->
    (e.key == Key.Spacebar).also { if (it && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) act() }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Paint.text, fill: Color = Color.Transparent) {
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(fill)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(24.dp), tint) }
}

enum class Kind { Main, Second, Danger, Delete }

@Composable
fun BigButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, kind: Kind = Kind.Main, enabled: Boolean = true) {
    val shape = RoundedCornerShape(28.dp)
    val (fill, ink) = when (kind) {
        Kind.Main -> Paint.brand to Paint.onBrand
        Kind.Second -> Paint.tint to Paint.onTint
        Kind.Danger -> Paint.bar to Paint.danger
        Kind.Delete -> Paint.danger to Paint.onDanger
    }
    Box(
        modifier.heightIn(min = 52.dp).clip(shape).background(if (enabled) fill else fill.copy(alpha = .38f))
            .then(if (kind == Kind.Danger) Modifier.border(1.5.dp, Paint.danger, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = ink, fontSize = 17.sp, fontWeight = Strong, textAlign = TextAlign.Center) }
}

@Composable
fun WordButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Paint.brand) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = color, fontSize = 16.sp, fontWeight = Strong) }
}

/** The bar at the bottom: a floating pill with equal parts. */
@Composable
fun BottomPill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Surface(
        modifier.widthIn(max = 520.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(36.dp)),
        shape = RoundedCornerShape(36.dp), color = Paint.bar, contentColor = Paint.text,
    ) {
        Row(Modifier.heightIn(min = 72.dp).padding(6.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically, content)
    }
}

@Composable
fun RowScope.PillItem(icon: ImageVector, label: String, onClick: () -> Unit, selected: Boolean? = null) {
    val ink = if (selected == true) Paint.onTint else Paint.text
    // The focused button or tab itself needs its name, not just a nested text node.
    val act = (if (selected == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.selectable(selected, role = Role.Tab, onClick = onClick))
        .semantics { contentDescription = label }
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(30.dp)).background(if (selected == true) Paint.tint else Color.Transparent)
            .then(act).heightIn(min = 60.dp).padding(vertical = 6.dp),
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), ink)
        Text(label, color = ink, fontSize = 13.sp, fontWeight = if (selected == true) Strong else FontWeight(550), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MainBar(tab: String, onTab: (String) -> Unit, modifier: Modifier = Modifier, tabs: List<Pair<String, ImageVector>> = Tabs) {
    BottomPill(modifier.selectableGroup()) {
        tabs.forEach { (name, icon) -> PillItem(icon, name, { onTab(name) }, selected = name == tab) }
    }
}

val Tabs = listOf("Photos" to Glyphs.Photo, "Videos" to Glyphs.Video, "Albums" to Glyphs.Album, "Trash" to Glyphs.Trash)

/** Three frames that fill up, like the frames in the icon. */
@Composable
fun StepMark(step: Int, on: Color, off: Color, label: String) {
    Row(Modifier.height(30.dp).clearAndSetSemantics { contentDescription = label }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        listOf(22, 30, 22).forEachIndexed { i, h ->
            Box(Modifier.size(11.dp, h.dp).clip(RoundedCornerShape(4.dp)).background(if (i < step) on else off))
        }
    }
}

@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, color = Paint.text, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp)

/** A page with a back button and a title, used by Settings and everything under it. */
@Composable
fun BackHead(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Glyphs.Back, "Back", onBack)
        PageTitle(title, Modifier.padding(start = 8.dp))
    }
}

@Composable
fun Group(title: String?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        if (title != null) Text(
            title, Modifier.padding(top = 24.dp, bottom = 2.dp).semantics { heading() },
            color = Paint.brand, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        )
        content()
    }
}

@Composable
private fun RowScope.RowText(title: String, detail: String?) {
    Column(Modifier.weight(1f)) {
        Text(title, color = Paint.text, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight(600))
        if (detail != null) Text(detail, Modifier.padding(top = 2.dp), Paint.soft, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
private fun PlainRow(icon: ImageVector?, act: Modifier, content: @Composable RowScope.() -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().then(act).heightIn(min = 68.dp).padding(vertical = 11.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            if (icon != null) Icon(icon, null, Modifier.size(24.dp), Paint.brand)
            content()
        }
        HorizontalDivider(color = Paint.line)
    }
}

@Composable
fun SettingRow(title: String, detail: String?, icon: ImageVector? = null, onClick: (() -> Unit)? = null) =
    PlainRow(icon, if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) { }) {
        RowText(title, detail)
        if (onClick != null) Icon(Glyphs.Next, null, Modifier.size(20.dp), Paint.soft)
    }

@Composable
fun SwitchRow(title: String, detail: String?, on: Boolean, icon: ImageVector? = null, onChange: (Boolean) -> Unit) =
    PlainRow(icon, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) { RowText(title, detail); Switch(on, null) }

@Composable
fun ChoiceRow(title: String, detail: String?, on: Boolean, onClick: () -> Unit) =
    PlainRow(null, Modifier.selectable(on, role = Role.RadioButton, onClick = onClick)) { RadioButton(on, null); RowText(title, detail) }

/** A calm message for a page without pictures. */
@Composable
fun EmptyNote(icon: ImageVector, title: String, detail: String, padding: PaddingValues) {
    Column(
        Modifier.fillMaxWidth().padding(padding).padding(horizontal = 36.dp, vertical = 96.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(Paint.tint), Alignment.Center) {
            Icon(icon, null, Modifier.size(32.dp), Paint.onTint)
        }
        Text(title, Modifier.padding(top = 8.dp), Paint.text, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(detail, color = Paint.soft, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
    }
}

/** Where the parts are that the tips point at. */
class Spots {
    var search by mutableStateOf<Rect?>(null)
    var handle by mutableStateOf<Rect?>(null)
    var photo by mutableStateOf<Rect?>(null)
}

val LocalSpots = staticCompositionLocalOf<Spots?> { null }

/** Space that the floating bars cover. */
val TopBarSpace: Dp = 76.dp
val BottomBarSpace: Dp = 104.dp
