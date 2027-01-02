# Changelogs

There is no release.

## Unreleased, 0.3.1-dev
- A keyboard works in photos and albums. In a photo, left and right show the next one, Enter makes it larger, I shows the details, F gives it a heart and Delete asks to move it to Trash. Space picks a photo or opens the menu of an album.
- Gallery says so when a frame of a video can't be saved. Before, nothing happened.
- Play tries again after a video could not be played.
- Security problems go to GoreeCloud Support, like those of every GoreeCloud app.
- The check on every finished APK allows one to eight widgets. Gallery has three.
- New tests use damaged files and a keyboard. Android 11, 13 and 17 are now part of the emulator matrix; Android 11 and 13 still need fixes before qualification.
- Tabs and action buttons carry their names on the focusable controls, and changes to the selection count have an explicit name and are politely announced for screen readers. Android 11 and 13 displayed two selected pictures while their test accessibility trees still reported one. These changes and the direct input-focus checks await emulator qualification.

## Unreleased, 0.3.0-dev
- Press and hold an album for a menu: pin, share, select, rename, change cover, move photos, archive, details and delete.
- Keep holding and drag to put an album in another place. Pinned albums stay first.
- Archived albums stay out of Photos, Videos, Albums and widgets. They are listed at the end of Albums, and archiving can be undone.
- A renamed album keeps its favorites, pin, cover, place and widget.
- The settings file also holds the choices for albums.

## Unreleased, 0.2.0-dev
- Three home screen widgets: On This Day, Album Frame and Favorites, in three sizes, light and dark.
- A new widget shows the picture from the icon until it is tapped, and covers itself again. It can also show photos always.
- Favorites remember the order in which the hearts were given.
- The check on every finished APK refuses an app with no widget or more than five.

## Unreleased, 0.1.1-dev
- Large libraries: sorting happens in the background, and a freeze of several seconds with 50,000 photos is gone.
- Selecting everything and moving thousands of photos works in parts, and says honestly when only a part was moved.
- A favorite stays a favorite when it moves to another album.
- Very large text fits on every page, and every button has words for a screen reader.
- Tests for only some photos, no photos and very large text.

## Unreleased, 0.1.0-dev
- The first version of the app: Photos, Videos, Albums, Trash, search, viewer, player, choosing several, choosing for other apps, setup, tips and settings.
- The Panorama icon, also in one color for themed icons.
- A check on every finished APK that refuses internet and network permissions.

## December 25, 2026
- Started GoreeCloud Gallery with its plan, records and roadmap.
- Documents only. No application code.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.6 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T00:15:27+00:00 |
