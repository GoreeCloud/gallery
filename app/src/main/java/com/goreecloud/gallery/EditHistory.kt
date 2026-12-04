package com.goreecloud.gallery

const val EDIT_HISTORY_LIMIT = 50

/** Immutable session-only edit snapshots. A continuous gesture occupies one undo slot. */
data class EditHistory(
    val current: EditSpec = EditSpec(),
    val past: List<EditSpec> = emptyList(),
    val future: List<EditSpec> = emptyList(),
    val gesture: String? = null
) {
    fun commit(next: EditSpec, key: String? = null): EditHistory {
        if (next == current) return this
        val merge = key != null && key == gesture
        // Returning to the gesture start must not leave an invisible undo step.
        if (merge && past.lastOrNull() == next) return EditHistory(next, past.dropLast(1))
        return EditHistory(next, if (merge) past else (past + current).takeLast(EDIT_HISTORY_LIMIT),
            emptyList(), key)
    }
    fun finishGesture() = if (gesture == null) this else copy(gesture = null)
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
