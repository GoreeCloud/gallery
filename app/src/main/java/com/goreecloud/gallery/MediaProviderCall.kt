package com.goreecloud.gallery

import android.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Bridge cancellation to the provider even while the IO thread is in a blocking call. */
internal suspend fun <T> mediaProviderCall(block: (CancellationSignal) -> T): T =
    withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { runCatching { signal.cancel() } }
            try {
                signal.throwIfCanceled()
                continuation.resumeWith(Result.success(block(signal)))
            } catch (e: Exception) {
                continuation.resumeWith(Result.failure(e))
            }
        }
    }
