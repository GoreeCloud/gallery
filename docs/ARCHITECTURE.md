# Architecture

> The first version is one module, `app`. The other modules follow with the features that need them.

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
| Photo list | Android MediaStore. Room follows when tags and ratings are built | Apache-2.0 |
| Pictures | Coil 3 | Apache-2.0 |
| Video | AndroidX Media3 | Apache-2.0 |
| Photo details | AndroidX ExifInterface | Apache-2.0 |
| Words in photos | Tesseract | Apache-2.0 |
| Search by meaning | SigLIP 2, tested against smaller models | Apache-2.0 |

Versions and checksums are pinned in `app/build.gradle.kts` and `gradle/verification-metadata.xml`. Each license is confirmed before its code or model is added.

## How the first version works
| File | Job |
| --- | --- |
| `Library.kt` | Reads Android's list, shares, and asks Android before anything changes |
| `Timeline.kt`, `Search.kt`, `Media.kt` | Rules for dates, layout and search. No Android screens, covered by unit tests |
| `Model.kt` | Holds what the screens show |
| `Thumbs.kt` | Shows the small pictures that Android makes. Gallery keeps no copy in a file |
| `Grid.kt`, `Home.kt`, `Viewer.kt`, `Player.kt`, `Setup.kt`, `Settings.kt` | Screens |
| `PickActivity.kt`, `OpenActivity` | The two doors for other apps |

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
Now: favorites and settings. Planned: tags, ratings, album order, the move journal, the search index and the encrypted private album. Tags, ratings, album order and settings export to an open JSON file. Photos stay in their normal folders.

## Android limits
- Changing or deleting a photo that another app made needs Android's approval prompt, unless the person grants media management.
- Exact places are hidden from an app until the person allows them.
- A person may allow only some photos. Gallery works with those.
- Some HEIC, RAW and video formats depend on the phone.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.2 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T20:32:16+00:00 |
