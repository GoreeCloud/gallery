package com.goreecloud.gallery

const val EDIT_HISTORY_LIMIT = 50

/** A transient baseline retains the undo/redo branch until a gesture actually changes it. */
data class GestureBaseline(val current: EditSpec, val past: List<EditSpec>, val future: List<EditSpec>)

/** Immutable session-only edit snapshots. A continuous gesture occupies one undo slot. */
data class EditHistory(
    val current: EditSpec = EditSpec(),
    val past: List<EditSpec> = emptyList(),
    val future: List<EditSpec> = emptyList(),
    val gesture: String? = null,
    private val baseline: GestureBaseline? = null
) {
    fun commit(next: EditSpec, key: String? = null): EditHistory {
        if (next == current) return if (key == gesture) this else finishGesture()
        if (key == null) return EditHistory(next, (past + current).takeLast(EDIT_HISTORY_LIMIT))
        val start = if (key == gesture && baseline != null) baseline else GestureBaseline(current, past, future)
        // Restore both history branches exactly, including an evicted oldest step and any redo.
        // Retain the baseline until gesture completion so moving away again is still one step.
        if (next == start.current) return EditHistory(next, start.past, start.future, key, start)
        return EditHistory(next, (start.past + start.current).takeLast(EDIT_HISTORY_LIMIT),
            emptyList(), key, start)
    }
    fun finishGesture() = if (gesture == null) this else copy(gesture = null, baseline = null)
    fun undo(): EditHistory = if (past.isEmpty()) finishGesture() else
        EditHistory(past.last(), past.dropLast(1), listOf(current) + future)
    fun redo(): EditHistory = if (future.isEmpty()) finishGesture() else
        EditHistory(future.first(), (past + current).takeLast(EDIT_HISTORY_LIMIT), future.drop(1))
}

enum class PhotoFilter(val label: String, val brightness: Int, val contrast: Int, val saturation: Int, val warmth: Int) {
    Natural("Natural", 0, 0, 0, 0),
    Vivid("Vivid", 5, 20, 35, 0),
    Soft("Soft", 8, -20, -10, 0),
    Mono("Monochrome", 0, 15, -100, 0),
    Warm("Warm", 3, 5, 10, 30),
    Cool("Cool", 0, 5, 5, -30),
    Fade("Fade", 12, -35, -30, 8);
    fun applyTo(spec: EditSpec) = spec.copy(brightness = brightness, contrast = contrast,
        saturation = saturation, warmth = warmth)
    fun matches(spec: EditSpec) = spec.brightness == brightness && spec.contrast == contrast &&
        spec.saturation == saturation && spec.warmth == warmth
}


/** Comparison is presentation-only; it never replaces the current edit snapshot. */
fun editorPreviewSpec(spec: EditSpec, showOriginal: Boolean): EditSpec =
    if (showOriginal) EditSpec() else spec
