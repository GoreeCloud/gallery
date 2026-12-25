// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.content.Context
import android.os.CancellationSignal
import android.util.Size
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.gif.AnimatedImageDecoder
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.Options
import coil3.size.pxOrElse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** A small picture of a photo or video, made and kept by Android. */
data class Thumb(val media: Media)

private class ThumbFetcher(private val thumb: Thumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val w = options.size.width.pxOrElse { 512 }.coerceIn(64, 1024)
        val h = options.size.height.pxOrElse { 512 }.coerceIn(64, 1024)
        val stop = CancellationSignal()
        val picture = suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { stop.cancel() }
            waiting.resumeWith(runCatching {
                options.context.contentResolver.loadThumbnail(thumb.media.uri, Size(w, h), stop)
            })
        }
        ImageFetchResult(picture.asImage(), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher = ThumbFetcher(data, options)
    }
}

/** Gallery's picture loader. It has no network part, and it keeps no pictures in a file of its own. */
fun galleryImages(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(Keyer<Thumb> { thumb, _ -> "thumb-${thumb.media.id}-${thumb.media.changed}" })
        add(ThumbFetcher.Factory())
        add(AnimatedImageDecoder.Factory())
    }
    .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
    .diskCache(null)
    .build()
