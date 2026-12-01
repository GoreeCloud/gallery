# GoreeCloud Gallery

Native Android, local-first photo and video gallery. Original MIT-licensed development preview, not a stable Samsung Gallery replacement.

## Current source
- Date-grouped photo timeline, volume/path-aware albums, favorites, filename/album search and photo/video filters. Three persisted grid densities, shared floating navigation, and bounded pinch/accessible button zoom in the photo preview.
- Android media permissions including selected-media access on Android 14+.
- Grid thumbnails, bounded photo previews, native video controls, media details, multi-select and original-file sharing with a metadata disclosure confirmation.
- System-confirmed recoverable trash request on Android 11+. No permanent delete.
- No internet permission, account, telemetry or automatic upload; favorites stay in local preferences. Shared originals may contain EXIF location data.
- Jetpack Compose and the pinned MIT GoreeCloud UI theme; see gc-ui-compose/UPSTREAM.md.

## Build
Android SDK 37.1, JDK 21, Gradle 9.4.1 (verify availability). Run:
    gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

## Gates and limitations
Developer preview. Official product icon, device acceptance, release signing, accessibility and large-library profiling are pending. No installation or deployment until the icon is verified. No editor, hidden vault, duplicate cleanup, trash browser/restoration, cloud sync, face recognition, or centralized MIPS runtime integration. Permission snapshots are hidden until revalidated on resume; physical permission and zoom acceptance remain pending. No real family media used in tests. Android 8/9 preview decoding is downsampled; video thumbnails require Android 10+.

License: MIT, with separately retained upstream UI MIT license. AndroidX and Android SDK retain their respective upstream licenses.
