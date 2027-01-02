# GoreeCloud Gallery

**Every photo. Only on your phone.**

A native Android gallery for viewing, finding, organizing and safely sharing the photos and videos on a phone. It is designed to have no internet access at all.

It is free and open source, and it needs no account. There are no ads, trackers or paid features.

> **In development.** The first version can be built and is tested on emulators with Android 14 and 16 and made-up pictures. There is no release yet. [What works](docs/IMPLEMENTED%20FEATURES.md) and what does not is listed honestly.

## What works now

- Photos, Videos, Albums and Trash, with a search bar that stays at the top
- A date handle that jumps to any month
- A photo viewer with zoom and details, and a video player with single steps
- Choosing several photos, favorites, and moving to an album or to Trash
- Press and hold an album to pin, share, rename, archive, move or delete it, or drag it to another place
- Choosing photos for other apps
- Three home screen widgets: On This Day, Album Frame and Favorites. A new one stays covered until you tap it
- Works with a keyboard too
- Setup in three steps, three short tips, light and dark

## What will set it apart

Planned, not built yet.

| | |
| --- | --- |
| **Safe Move** | An original stays until its copy has been checked, even if the phone stops halfway |
| **Clean Share** | See the private details inside a photo and remove them from the copy you share |
| **Date Repair** | Find photos with wrong dates and fix them, with every change shown first |
| **Private Search** | Search by what a photo shows and the words in it, on the phone. An optional add-on |
| **Hand-Over** | Let someone swipe through only the photos you picked |
| **Space Review** | Find duplicates, bursts and very large videos. You choose, and Trash comes first |

## How it will be built

| Part | Technology |
| --- | --- |
| App | Kotlin and Jetpack Compose with [GoreeCloud UI](https://github.com/GoreeCloud/gc-ui) |
| Moves | One tested engine, shared with [GoreeCloud Files](https://github.com/GoreeCloud/files) |
| Recognition | Open models that run on the phone, in a separate add-on |
| Platform | Android 11 and later |

## Find your way around

- [Roadmap](docs/ROADMAP.md)
- [Planned features](docs/PLANNED%20FEATURES.md) and [implemented features](docs/IMPLEMENTED%20FEATURES.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Integrations](docs/INTEGRATIONS.md)
- [Competitive objectives](docs/COMPETITIVE-OBJECTIVES.md)
- [Security and privacy](SECURITY.md)
- [Changelogs](docs/CHANGELOGS.md)

## Setup

You need JDK 21, Gradle 9.7.1 and the Android SDK with platform 37.1 and build tools 36.0.0.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
python3 ci/check_apk.py "$ANDROID_HOME/build-tools/36.0.0/aapt2" app/build/outputs/apk/debug/app-debug.apk
```

`ci/walk.sh` uses the app on an emulator, with all photos, some photos, none, and very large text. It keeps a picture of every screen. `ci/large_library.sh 50000` fills an emulator with made-up photos. Both refuse to run on a real phone.

## License

[Apache-2.0](LICENSE). The app lists the open-source parts inside it. The name and icon are not covered by the code license.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T00:15:27+00:00 |
