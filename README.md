# GoreeCloud Gallery

Native Android, local-first photo and video gallery. Original MIT-licensed development preview, not a stable Samsung Gallery replacement.

## Current source
- Date-grouped photo timeline, volume/path-aware albums, favorites, filename/album search and photo/video filters. Three persisted grid densities, shared floating navigation, and bounded pinch/accessible button zoom in the photo preview.
- Android media permissions including selected-media access on Android 14+.
- Grid thumbnails, bounded photo previews, native video controls, media details, multi-select and original-file sharing with a metadata disclosure confirmation.
- System-confirmed recoverable trash and restore requests on Android 11+; trash visibility depends on Android permissions and provider. No permanent-delete action.
- Non-destructive rotate, flip and center-square crop with preview/reset and explicit new JPEG copy on Android 10+. Output is bounded to 2048 px on the longest edge, omits original embedded metadata and does not preserve animation/transparency. Original is never opened for writing.
- No internet permission, account, telemetry or automatic upload; favorites stay in local preferences. Shared originals may contain EXIF location data.
- Jetpack Compose and the pinned MIT GoreeCloud UI theme; see gc-ui-compose/UPSTREAM.md.

## Build
Android SDK 37.1, JDK 21, Gradle 9.4.1 (verify availability). Run:
    gradle :app:testDebugUnitTest :app:assembleDebug :app:lintDebug

## Gates and limitations
Developer preview. The Mosaic Stack icon has founder visual approval; native icon integration is merged in 0.1.10-dev. Package and mask acceptance, device acceptance, release signing, accessibility and large-library profiling remain pending. No installation or deployment until the icon is verified. No full-resolution or RAW editor, hidden vault, automated duplicate cleanup, cloud sync, face recognition, or centralized MIPS runtime integration. Permission snapshots are hidden until revalidated on resume; physical permission and zoom acceptance remain pending. No real family media used in tests. Android 8/9 preview decoding is downsampled; video thumbnails require Android 10+.

Software license: [MIT](LICENSE), with separately retained upstream UI MIT license. The approved brand artwork and native visual derivatives are excluded from the software license; see [branding provenance and rights](branding/README.md). AndroidX and Android SDK retain their respective upstream licenses.

### Album copying (Android 10+)
Select up to 20 supported photos/videos, then choose Actions → Copy to album (or Copy from the viewer). Enter a new or existing Gallery album name. Copies are streamed to new app-owned pending MediaStore rows in `DCIM/GoreeCloud Gallery/<name>/`, with byte count and SHA-256 readback checked before publishing each item. Originals are never opened for writing. The Android-accessible source stream is copied without re-encoding; embedded metadata may remain, and Android may redact location data. Verification compares the copied accessible bytes, not necessarily the unredacted physical original. Unsupported formats are rejected; partial success is reported and already-published copies remain. Empty physical albums, arbitrary folder moves, and runtime provider/device qualification are not yet supported.

### Local playback and slideshow
The video viewer has explicit play/pause, ten-second seek controls, elapsed/duration labels, preparation and retry states. Leaving the foreground disposes the player; playback must be started again. Photo-only slideshows advance within the current filtered gallery, skip videos, offer 3/5/10-second intervals and stop at the last photo or when backgrounded, permissions are revalidated, or a media action opens. No network permission, autoplay or media writes. Runtime playback and slideshow acceptance remains pending.

### Advanced photo edits and duplicate review
Photo editor adds bounded brightness, contrast, saturation and centered Original/1:1/4:3/3:4/16:9 crop presets. Same explicit save-copy path; no source overwrite. Privacy → Check exact duplicates compares accessible streams for same-size candidates, checks up to 500 candidates and 1 GiB of declared media size, and keeps results only in memory. A SHA-256 and length match identifies accessible-byte matches, not necessarily unredacted originals. Unknown sizes, distinct-size media, unreadable files and scans beyond limits are excluded. No automatic cleanup, trash or deletion. Scan is canceled on dismissal/background/permission refresh. Actual device behavior is pending qualification.

### Freeform crop and duplicate comparison
Freeform crop provides independently adjustable percentage trims on all four edges with bounded nonempty output and a live save-copy preview. Rotation/flip resets the trims. Duplicate review provides two local thumbnails, names, albums, byte sizes, favorite markers and paged match/group navigation; no recommendations to delete and no file writes. Device acceptance remains pending.

### Edit history and local filters
Undo and redo retain up to 50 preceding edit snapshots in memory for the current editor session. Slider gestures are coalesced; a new edit after undo discards the redo branch. Reset is undoable. Natural, Vivid, Soft, Monochrome, Warm, Cool and Fade presets set tone adjustments without changing crop or orientation. Warmth is independently adjustable. No bitmap history or edit-state persistence; saved output is still an explicit new JPEG copy. Device acceptance remains pending.

### Original comparison (0.1.8-dev)
View original toggles to a bounded, unedited preview without changing edit history. Editing and save-copy are paused until Return to edits; the original is never written. Returning a continuous slider to its starting value removes the redundant undo step. The preview is not a full-resolution comparison. Exact PR #9 hosted build/test/lint passed ([run 47372531720](https://github.com/GoreeCloud/gallery/actions/runs/47372531720)); device acceptance remains pending.

### Content-first browsing (0.1.9-dev)
Albums and recoverable trash use flat, lazy thumbnail rows without card wrappers. Grid density is a compact menu beside the item count; the photo grid remains media-first. Album covers use deterministic URI tie ordering, and Back closes the active viewer or selection before leaving its album. Exact PR #10 hosted CI passed ([run 47373529014](https://github.com/GoreeCloud/gallery/actions/runs/47373529014)); visual/device acceptance remains pending.

### Official icon integration (0.1.10-dev)
Approved Mosaic Stack source is pinned to brand-assets commit cf65a324f80e5178c08a2be49817f8d9a3c90e48. Native legacy and adaptive vector resources use the original geometry and colors; adaptive foreground is centered and uniformly scaled to stay within a conservative 66dp safe circle. Source integrity checks and exact PR #11 hosted build/test/lint passed ([run 47374572122](https://github.com/GoreeCloud/gallery/actions/runs/47374572122)); actual launcher rendering and APK inspection are separate gates. No external artwork rights are granted.

### Immersive viewer refinement (0.1.11-dev)
Media details move into an explicit scrollable dialog. Share and Edit remain immediately accessible; album copying, system-confirmed trash, and slideshow controls move into More. Stop slideshow remains directly visible. The details and menu reset on media, permission revision and foreground changes; missing capture dates, dimensions and byte counts are shown as unavailable rather than misleading values. No new metadata extraction or media access. Exact PR #12 hosted build/test/lint passed (run 47375439031). Visual and device acceptance remain pending.

### Reliability and privacy (0.1.12-dev)
A slider returned to its initial value restores the exact prior undo/redo history, even at the 50-step limit or after undo. A continued gesture across its starting value remains a single undo slot. Legacy Android full backup is explicitly disabled alongside existing Android 12+ data extraction exclusions. Replace lint-reported equivalent URI, preference and bitmap calls with existing AndroidX KTX helpers; no added dependencies or permissions. Exact PR #13 hosted CI passed (47376861157); physical acceptance pending.

### Media decoding bounds (0.1.13-dev)
Limit simultaneous thumbnail provider work to two requests, cancel queued requests and signal Android thumbnail/query providers when a request is canceled. Background main thumbnails and photo previews are cleared; changed media entries cannot reuse a previous bitmap. No global or persistent thumbnail cache or new permissions. Legacy bitmap decoding and ImageDecoder may finish an in-flight decode after cancellation; its result is not published to a canceled request. Provider responsiveness and large-library memory/performance remain subject to device profiling.

### Visual correction candidate (0.1.14-dev)
Founder rejected the installed 0.1.12-dev appearance on December 4, 2026. Replace the floating five-route shell and Unicode glyphs with a compact four-destination flat bar, original functional line icons, contextual search/filter menus, dense media-first timeline, unboxed cover grid, permission empty state and flat settings. Move the editor into a full-screen preview workspace with Adjust/Crop/Filters and explicit export disclosure. Initial candidate actual synthetic renders identified system-bar contrast, white letterboxing and stacked slider issues; follow-up source corrects these using system-aware edge-to-edge, pinned dark canvas tokens and a single continuous active adjustment. Re-render is pending. Use the existing pinned GC UI palette and typography; no new permissions or dependencies. This is a source correction candidate, not approved VFS reference or rendered acceptance. See docs/VISUAL-CORRECTION.md.

## Development records
- [Changelogs](docs/CHANGELOGS.md)
- [Implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Planned features](docs/PLANNED%20FEATURES.md)
- [Roadmap](docs/ROADMAP.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Integrations](docs/INTEGRATIONS.md)

Navigation correction: founder rejected previous bottom glyphs. Proposed text-led Photos / Albums / Favorites navigation with secondary tools in the header and canonical GC UI action glyphs; see docs/VISUAL-CORRECTION.md. New render and founder review required.

Founder preference update: labeled glyph navigation restored with proposed mosaic, stacked album and star vectors (outline/solid states); old text-only proposal superseded. Shared action glyphs and official launcher retained. Exact glyph/render review pending.

### 0.1.15-dev — founder device feedback
Founder device feedback Dec 4, 2026: praised the new glyphs as amazing/high quality; retain exact Photos/Albums/Favorites glyph resources, labeled combination, and current visual direction (not full VFS approval). Requested album deletion, Settings bottom destination, rounded Photos thumbnails by default with settings option, less top whitespace. 0.1.15-dev candidate adds fourth Settings destination using pinned gear and filled derivative; persistent Square/Rounded (8dp default)/Extra rounded (14dp) preference on Photos only; compact 48dp minimum header with single title and count/density in overflow, tighter day sections. Album deletion via tile overflow or album detail overflow requires full photo/video access, Android 11+, exact volume/path identity, full unfiltered album plan (up to 2000 entries), explicit app confirmation, fresh complete media requery and exact membership/metadata match before Android system trash prompt. No permanent deletion, no automatic permission changes, no removal of non-media folder contents; restore via Recently deleted where Android permits. Large albums require smaller explicit selections, partial access disables album action. No actual deletion of user's personal media during QA. Three JVM tests added; exact native CI, local build and runtime validation pending.

### 0.1.16-dev
Founder device feedback: Settings appearance praised; existing design and glyphs retained. Photos default Extra rounded (14dp), existing explicit corner choices preserved; default Comfortable spacing 7dp, Compact 4dp and Spacious 10dp options. Local newest/oldest timeline setting. Long-press photo/video opens flat native media sheet with preview, Favorite, Hide/Unhide in Gallery, Share original, Edit photo (when supported), Copy to album, Details, Select multiple, and Android-confirmed trash (when supported). Existing multi-select remains available explicitly. Hidden marks are app-local URI preferences, not encryption; other apps and explicit Recently deleted may show files. Normal Photos/Albums/Favorites/search and duplicate review exclude hidden items. Hidden media accessible through Settings, no permission expansion, whole-album trash blocked if hidden media are included. Retained URI marks may affect provider ID reuse; future stable identity/vault work required. No new dependencies or permissions; two new JVM tests plus updated default test. Candidate 0.1.16-dev, source only until exact build and runtime validation.
