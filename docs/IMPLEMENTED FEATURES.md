# Implemented features

Native Android source only (min SDK 26, target 35). API-specific behavior is qualified separately.

| Area | Implemented source behavior | Limit / evidence |
| --- | --- | --- |
| Library | Date timeline, volume/path-aware albums, favorites, filename/album search, photo/video filtering, three densities | Android selected-media access; revalidation on resume; large-library profiling pending |
| Viewer | Bounded thumbnails/photo preview, pinch and accessible zoom, local video play/pause/seek, details | Video thumbnails Android 10+; runtime acceptance pending |
| Media engine | Two concurrent thumbnail operations, cancel queued and provider requests, clear background photo previews | 0.1.13-dev merged; hosted and main CI passed; legacy/native decoder cancellation best effort; profiling pending |
| Visual correction | Flat four-route shell, compact icon actions, media-first timeline/album covers, full-screen editor with grouped tools | 0.1.14-dev candidate; founder rejected previous installed UI; visual acceptance failed until re-review |
| Viewer refinement | Compact primary actions, contextual menu and scrollable media details; missing metadata accurately labeled | 0.1.11-dev merged after hosted CI; visual/device acceptance pending |
| Slideshow | Photo-only, 3/5/10-second intervals; foreground and permission lifecycle controls | Device acceptance pending |
| Organization | Multi-select, original sharing with disclosure, SHA-256 checked copy-first album creation | Android 10+ copies, max 20; accessible source stream only; no arbitrary moves |
| Appearance | Settings bottom tab, configurable Photos corners default rounded; compact header | 0.1.15-dev candidate, glyph direction praised; exact runtime review pending |
| Album removal | Full-library album trash with explicit confirmation and fresh identity/membership validation | 0.1.15-dev candidate, Android 11+, full photo/video access, max 2000 items, no permanent removal or folder deletion |
| Recovery | Android system-confirmed trash and restore | Android 11+; provider visibility varies; no permanent deletion |
| Editor | Rotate, flip, aspect and freeform crops, brightness, contrast, saturation, warmth, seven presets, 50-step bounded history | New JPEG up to 2048px; metadata/animation/transparency not preserved; originals never opened for write |
| Comparison | Original/edited toggle, separate presentation state; save and edits paused while original shown | 0.1.8-dev exact PR hosted CI passed; device qualification pending |
| Browsing refinement | Flat lazy album/trash rows, compact density menu, stable album cover and contextual Back | 0.1.9-dev exact PR CI passed; visual fidelity pending |
| Duplicates | In-memory exact accessible-byte review and paged comparison | 500 candidates / 1 GiB declared size; no automatic removal |
| Branding | Founder-approved Mosaic Stack source; legacy and adaptive launcher vectors | 0.1.10-dev merged; source pin, geometry and exact-head native CI passed; actual launcher acceptance pending |
| Reliability | Preserve bounded undo and redo on no-op gestures, explicit legacy backup disable, equivalent KTX calls | 0.1.12-dev merged; hosted CI passed; runtime acceptance pending |
| Privacy | No Internet permission, account, telemetry or automatic upload; backup disabled in manifest | Original-file sharing/copy may retain metadata; no centralized runtime enforcement claim |

Verified baseline: PR #8 exact head 49ae9cc6f80041ed89d8338f2c92aa86f2d6e1d4 hosted unit tests, assembly and lint passed. Physical-device, icon, visual fidelity and signed-release gates remain open. See README for limitations.

## 0.1.16-dev candidate
Founder device feedback: Settings appearance praised; existing design and glyphs retained. Photos default Extra rounded (14dp), existing explicit corner choices preserved; default Comfortable spacing 7dp, Compact 4dp and Spacious 10dp options. Local newest/oldest timeline setting. Long-press photo/video opens flat native media sheet with preview, Favorite, Hide/Unhide in Gallery, Share original, Edit photo (when supported), Copy to album, Details, Select multiple, and Android-confirmed trash (when supported). Existing multi-select remains available explicitly. Hidden marks are app-local URI preferences, not encryption; other apps and explicit Recently deleted may show files. Normal Photos/Albums/Favorites/search and duplicate review exclude hidden items. Hidden media accessible through Settings, no permission expansion, whole-album trash blocked if hidden media are included. Retained URI marks may affect provider ID reuse; future stable identity/vault work required. No new dependencies or permissions; two new JVM tests plus updated default test. Candidate 0.1.16-dev, source only until exact build and runtime validation.

## 0.1.17-dev dependent candidate
0.1.17-dev dependent candidate: read-only library storage from current permission-filtered MediaStore metadata, excluding hidden and trashed media. Counts, known logical byte sizes, unknown sizes, per-type totals, and top 20 large files; no byte reading, network, permissions, deletion or full-device storage claim. Open from Settings, flat content-first layout and existing viewer for explicitly selected rows. Exact byte sums via BigInteger; deduplicate URI; unknown MIME remains Other; stable size/URI ordering. Four JVM tests; source candidate pending CI/runtime. Depends on PR #15, not a release.

0.1.17-dev hardening: bulk favorite/unfavorite, confirmed bulk hide/unhide, viewer hide/unhide, idempotent local marks preserving unrelated entries; share/trash require exact accessible selection (max 2000), cancel pending share rather than silently intersect after refresh. Lifecycle/action guards; duplicate review always excludes hidden. Storage calculation off UI thread, cooperative cancellation, bounded top20 heap, exact size sums. Three extra regression tests; existing 0.1.16 install unchanged. No claim of atomic provider identity across a later Android system confirmation, encrypted vault, visual or runtime acceptance.
