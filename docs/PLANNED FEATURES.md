# Planned features

Everything here is planned and not built.

## Signature features
| Feature | What it does | Accepted when |
| --- | --- | --- |
| Safe Move | Copies a photo, checks the copy, then removes the original | Nothing is lost in 1,000 interrupted moves |
| Clean Share | Shows the private details inside a photo and removes the chosen ones from the shared copy | An independent tool finds none of the removed details, and the original is unchanged |
| Date Repair | Finds wrong dates and suggests the right one from the photo's own details or file name | Every change is shown first and can be undone |
| Private Search | Finds photos by what they show and by the words in them, on the phone | The right photo is in the first 12 results for 8 of 10 test searches |
| Hand-Over | Lets someone swipe through only the photos that were picked. Leaving needs the screen lock | Tests cannot reach another photo, the share menu or notifications' photo previews |
| Space Review | Groups duplicates, bursts and very large videos, and suggests what to remove | Nothing is removed without a choice, and everything goes to Trash first |

## Everyday features
| Area | Features |
| --- | --- |
| Photos and Videos | Timelines by day, month and year, fast date scrolling, favorites. Photos shows only photos and Videos only videos. A setting shows both in Photos |
| Albums | Built: device folders and own albums, hidden and archived folders, and own order. Planned: sorting for each album, and choosing several albums |
| Viewer | Smooth zoom, HDR, motion photos, panoramas, GIF, RAW previews, and video speed and frame controls |
| Editor | Crop, rotate, straighten, light, color, markup and blur. Saves a copy unless the person chooses otherwise |
| Organizing | Tags, ratings, batch rename, SD card and USB storage |
| Trash | Days left on every item, restore one or all, and empty |
| Private album | Encrypted on the phone, opened with the screen lock, with an encrypted export |
| Places | A map drawn from country and city outlines inside the app |
| Words and codes | Copy the words in a photo, and open a QR code in it, from the viewer and only on the phone. Comes with Private Search |
| Other apps | Default photo viewer, photo picker for other apps, wallpaper, print and slideshow |
| Widgets | Built: On This Day, Album Frame and Favorites. Photos in the planned private album never appear in them |
| Settings | Grouped and searchable, with support center, FAQ, feedback, GitHub link, version, About, changelog and known issues |

## No internet access
- Neither the app nor its Private Search add-on contains the Android internet permission.
- An automatic check reads the finished APK and fails the build if the permission is there, also when a library added it.
- The AI section in Settings has no server address or key. It says that Gallery's own features run on the phone.
- Gallery cannot check for updates. They arrive through GoreeCloud App Store or an APK that the person installs.
- Help, FAQ and the changelog are inside the app. Feedback opens another app or saves a report file.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.4 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T00:15:27+00:00 |
