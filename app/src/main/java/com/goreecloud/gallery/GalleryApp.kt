// SPDX-License-Identifier: Apache-2.0
package com.goreecloud.gallery

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.goreecloud.ui.material3.GoreeScreenshots

class GalleryApp : Application(), SingletonImageLoader.Factory {
    val library by lazy { Library(this) }
    val choices by lazy { ChoiceStore(this) }
    lateinit var screenshots: GoreeScreenshots
        private set

    override fun onCreate() {
        super.onCreate()
        screenshots = GoreeScreenshots.install(this, startsBlocked = false)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = galleryImages(this)
}
