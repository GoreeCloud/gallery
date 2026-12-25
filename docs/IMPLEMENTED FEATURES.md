# Implemented features

Version 0.1.1-dev, in development. There is no release.

| Feature | How it is tested | Known limits |
| --- | --- | --- |
| Photos and Videos by date, with pictures of different sizes | Unit tests of dates and layout, walk-through on an emulator | Measured with 50,000 items on an emulator, not on a phone |
| Date handle | Walk-through | |
| Search by name, album and date | Unit tests, walk-through | It does not know what is in a photo |
| Albums, new albums and moving photos into them | Walk-through | Only on the same storage. Android allows albums in DCIM and Pictures |
| Trash with days left, restore and empty | Walk-through, emptying is not tested | Android removes items by itself, usually after 30 days |
| Photo viewer with zoom, details and favorites | Walk-through, zoom is not tested automatically | The place in a photo is not shown |
| Video player with single steps, speed, sound and saved frames | Walk-through with a small MP4 | Formats depend on the phone |
| Choosing several, with sliding | Walk-through, sliding is not tested automatically | |
| Choosing photos for other apps | Unit tests, walk-through | |
| Sharing without the place | Test that reads the shared view | Android 11 can't remove it, so Gallery warns first |
| Setup in three steps, three tips, light and dark | Walk-through | English only |
| Settings, support, bug report, About | Walk-through | Frosted glass is not built |
| All photos, only some, or none | Walk-through of each | |
| Text twice as large, and words for every button | Walk-through that fails when a button has no words | Not tried with a screen reader by a person |
| Large jobs, such as moving 5,000 photos | A test restores 2,100 photos in two parts, and stops halfway | Android asks once for every 2,000. More than 500 can't be shared at once |
| No internet permission | Check on every finished APK, with its own tests | |

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T22:48:06+00:00 |
