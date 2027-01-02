# Implemented features

Version 0.3.1-dev, in development. The walk-through runs on test phones with Android 14 and 16. Android 11 to 13, 15 and 17 are not tested. There is no release.

| Feature | How it is tested | Known limits |
| --- | --- | --- |
| Photos and Videos by date, with pictures of different sizes | Unit tests of dates and layout, walk-through on an emulator | Measured with 50,000 items on an emulator, not on a phone |
| Date handle | Walk-through | |
| Search by name, album and date | Unit tests, walk-through | It does not know what is in a photo |
| Albums, new albums and moving photos into them | Walk-through | Only on the same storage. Android allows albums in DCIM and Pictures |
| Album menu after a long press: pin, share, select, rename, change cover, move photos, archive, details and delete | Unit tests, and a walk-through of every action except sharing, light and dark, very large text and a phone on its side | Several albums at once can't be chosen yet. Some folders keep their name, and the menu says why |
| Own order of albums by dragging, with pinned albums first | Unit tests, and a walk-through that drags | A screen reader gets "Move earlier" and "Move later" |
| Archived albums | A walk-through that archives, undoes and brings back, and checks that no file moved | They stay in Android's own list, so other apps still see them |
| Trash with days left, restore and empty | Walk-through, emptying is not tested | Android removes items by itself, usually after 30 days |
| Photo viewer with zoom, details and favorites | Walk-through, zoom is not tested automatically | The place in a photo is not shown |
| Video player with single steps, speed, sound and saved frames | Walk-through with a small MP4 | Formats depend on the phone |
| Choosing several, with sliding | Walk-through, sliding is not tested automatically | |
| Choosing photos for other apps | Unit tests, walk-through | |
| Sharing without the place | Test that reads the shared view | Android 11 can't remove it, so Gallery warns first |
| Widgets: On This Day, Album Frame and Favorites, each in three sizes | Unit tests, and a walk-through on a small test home screen: every size and state, light and dark, very large text, no access | Shows photos, not videos. Not tried with a screen reader by a person |
| Covering a widget until a tap, and again afterwards | A test waits for it | Android decides the exact moment, between one and two minutes |
| A photo that was deleted leaves the widget | A test deletes one outside of Gallery | It takes a few seconds, longer while the phone sleeps |
| Setup in three steps, three tips, light and dark | Walk-through | English only |
| Settings, support, bug report, About | Walk-through | Frosted glass is not built |
| All photos, only some, or none | Walk-through of each | |
| Text twice as large, and words for every button | Walk-through that fails when a button has no words | Not tried with a screen reader by a person |
| Large jobs, such as moving 5,000 photos | A test restores 2,100 photos in two parts, and stops halfway | Android asks once for every 2,000. More than 500 can't be shared at once |
| Keyboard: moving around, opening, picking, the menu of an album, and keys in a photo | A test that never touches the screen | The place of the keyboard is hard to see on a photo. In a larger photo the keys can't move the picture |
| Damaged, empty, mislabeled and very large files | A test opens eleven of them, and checks that no file changed | A picture that can't be shown is an empty colored square between the photos |
| No internet permission | Check on every finished APK, with its own tests | |

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T00:15:27+00:00 |
