package com.tide.watch.service

internal object AlbumSwipe {
    private const val IMAGE_ROW = 0.38f

    fun row(
        first: Pair<Int, Int>?,
        latest: Pair<Int, Int>?,
        width: Int,
        height: Int,
    ): Int? {
        if (first == null || first != latest || first.first !in 1 until first.second) return null
        if (width <= 0 || height <= width) return null
        return (height * IMAGE_ROW).toInt()
    }
}
