package com.goreecloud.gallery

import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/** Only metadata already present in the authorized MediaStore snapshot; no additional reads. */
internal fun mediaDetailRows(entry: MediaEntry): List<Pair<String, String>> = listOf(
    "File name" to entry.name,
    "Album" to entry.album,
    "Format" to entry.mime.takeIf { it.isNotBlank() && it != "application/octet-stream" }.orEmpty().ifEmpty { "Unavailable" },
    "Dimensions" to if (entry.width > 0 && entry.height > 0) "${entry.width} × ${entry.height} px" else "Unavailable",
    "Size" to if (entry.bytes > 0) NumberFormat.getIntegerInstance().format(entry.bytes) + " bytes" else "Unavailable",
    "Media date" to if (entry.taken > 0) DateFormat.getDateTimeInstance().format(Date(entry.taken)) else "Unavailable"
)
