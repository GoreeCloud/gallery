# Security and privacy

> In development. The part about internet access and permissions is built and checked. The private album, Clean Share and moves to other storage are planned.

## No internet access
- Neither the app nor its Private Search add-on contains the Android internet permission.
- An automatic check reads the finished APK and fails the build if the permission is there, also when a library added it. Tests prove that it refuses.
- Media3, the video library, asks to see the network state. Gallery removes that permission too.
- No network part of Coil or Media3 is in the app, and the player accepts only files that Android hands over.
- The AI section in Settings has no server address or key. It says that Gallery's own features run on the phone.
- Gallery cannot check for updates. They arrive through GoreeCloud App Store or an APK that the person installs.
- Help, FAQ and the changelog are inside the app. Feedback opens another app or saves a report file.

## Permissions
Gallery asks for photos and videos, and works when only some or none are allowed. It asks for nothing else. It does not ask for the places inside photos, for all files, or for notifications.

## What other apps can do
| Door | What it allows |
| --- | --- |
| Open a photo or video with Gallery | Gallery shows that one file and nothing else |
| Ask Gallery for photos | The other app gets only what the person picks, to look at. On Android 12 and later the place is left out |

Everything that changes a photo that another app made goes through Android's own question.

## Rules
1. An original is removed only after its copy was checked, or after it is in Trash.
2. Clean Share works on a copy and never changes the original.
3. Pictures and file names from other apps are untrusted. Limits stop a damaged file from crashing the app. A test opens damaged, mislabeled and very large files.
4. The private album uses Android's protected keystore and a proven library. No cryptography of our own.
5. Private photos never appear in widgets, recent apps, search, notifications or logs.
6. Other apps get only the items that the person picked for them.
7. Permissions are asked for when they are needed. Refusing one leaves the rest of the app working.
8. No analytics, ads or trackers. Logs hold no file names, places or pictures.

## Threats to work through first

| Threat | First answer |
| --- | --- |
| The app stops in the middle of a move | Journal, checked copies, originals last |
| A library quietly adds internet access | A check on the finished APK |
| A harmful picture attacks a decoder | Android's own decoders first, limits, and current libraries |
| Someone picks up an unlocked phone | Screen lock for the private album and for leaving Hand-Over |
| Hidden details survive in a shared copy | An independent tool checks every supported format |

## Report a problem
Use the [private form of GoreeCloud Support](https://github.com/GoreeCloud/support/security/advisories/new), which takes security problems of every GoreeCloud app. It needs a GitHub account. Say that it is about Gallery, and which version. Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | In development |
| Internal document revision | rev.3 |
| External document version | 1.0.0 |
| Last edited | 2027-01-02T00:15:27+00:00 |
