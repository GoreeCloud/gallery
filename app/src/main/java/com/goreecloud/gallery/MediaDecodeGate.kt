package com.goreecloud.gallery

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** A process-local admission bound, never a bitmap cache. */
internal class MediaDecodeGate(maxConcurrent: Int) {
    private val permits = Semaphore(maxConcurrent)
    suspend fun <T> run(block: suspend () -> T): T = permits.withPermit { block() }
}

internal val thumbnailDecodeGate = MediaDecodeGate(2)
