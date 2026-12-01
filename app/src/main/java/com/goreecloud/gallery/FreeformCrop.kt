package com.goreecloud.gallery

/** Each value is the percentage removed from the corresponding oriented-image edge. */
data class FreeformCrop(val left: Int = 0, val right: Int = 0, val top: Int = 0, val bottom: Int = 0) {
    init {
        require(listOf(left, right, top, bottom).all { it in 0..90 })
        require(left + right <= 90 && top + bottom <= 90)
    }
}

fun freeformBounds(width: Int, height: Int, crop: FreeformCrop): CropBounds {
    require(width > 0 && height > 0)
    fun trim(size: Int, percent: Int) = (size.toLong() * percent / 100L).toInt()
    val x = trim(width, crop.left)
    val y = trim(height, crop.top)
    return CropBounds(x, y, (width - x - trim(width, crop.right)).coerceAtLeast(1),
        (height - y - trim(height, crop.bottom)).coerceAtLeast(1))
}
