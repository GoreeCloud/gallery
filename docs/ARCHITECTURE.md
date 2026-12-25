# Architecture

> Planned. Nothing here is built.

## Modules

| Module | Job |
| --- | --- |
| `app` | Screens, navigation, widgets and settings |
| `library` | Reads Android's media index and adds tags, ratings, albums and dates |
| `engine` | Copy, check, move, journal and undo. No Android screens. Shared with GoreeCloud Files |
| `details` | Reads, repairs and removes hidden photo details. No Android screens |
| `vault` | The private album and its encrypted export |
| `search-addon` | A separate APK with the recognition models and the search index |

## Technology

| Part | Planned choice | License to confirm |
| --- | --- | --- |
| Screens | Kotlin and Jetpack Compose with the GoreeCloud UI Android library | MIT |
| Photo list | Android MediaStore, plus Room for what Gallery adds | Apache-2.0 |
| Pictures | Coil 3 | Apache-2.0 |
| Video | AndroidX Media3 | Apache-2.0 |
| Photo details | AndroidX ExifInterface | Apache-2.0 |
| Words in photos | Tesseract | Apache-2.0 |
| Search by meaning | SigLIP 2, tested against smaller models | Apache-2.0 |

Versions are pinned when the first code is written. Each license is confirmed before its code or model is added.

## Private Search is a separate add-on
Recognition models are large, so they are installed only by those who want them. The add-on has no internet permission either. Without it, Gallery still searches names, dates, albums, tags and places.

## Safe Move
1. Write the plan to the journal.
2. Copy to a temporary name and save it to disk.
3. Compare the SHA-256 values of both files.
4. Give the copy its final name without overwriting anything.
5. Remove the original, then close the journal entry.

After an interruption, the engine looks at the real files again. If it cannot tell what happened, it keeps both and says so.

## Data on the phone
Tags, ratings, favorites, album order, the move journal, the search index and the encrypted private album. Tags, ratings, album order and settings export to an open JSON file. Photos stay in their normal folders.

## Android limits
- Changing or deleting a photo that another app made needs Android's approval prompt, unless the person grants media management.
- Exact places are hidden from an app until the person allows them.
- A person may allow only some photos. Gallery works with those.
- Some HEIC, RAW and video formats depend on the phone.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T16:01:33+00:00 |
