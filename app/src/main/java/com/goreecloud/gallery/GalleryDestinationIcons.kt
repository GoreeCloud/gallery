package com.goreecloud.gallery

/** Explicit route-to-symbol mapping. Labels supply accessible names; vectors are decorative. */
internal fun galleryDestinationIcon(name: String): Int = when (name) {
    "Photos" -> R.drawable.gc_photo
    "Albums" -> R.drawable.gc_albums
    "Favorites" -> R.drawable.gc_favorite
    "Trash" -> R.drawable.gc_trash
    "Privacy" -> R.drawable.gc_shield
    else -> error("Unknown Gallery destination: $name")
}
