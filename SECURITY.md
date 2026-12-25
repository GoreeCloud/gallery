# Security and privacy

> Planned. Nothing here is implemented or tested yet.

## No internet access
- Neither the app nor its Private Search add-on contains the Android internet permission.
- An automatic check reads the finished APK and fails the build if the permission is there, also when a library added it.
- The AI section in Settings has no server address or key. It says that Gallery's own features run on the phone.
- Gallery cannot check for updates. They arrive through GoreeCloud App Store or an APK that the person installs.
- Help, FAQ and the changelog are inside the app. Feedback opens another app or saves a report file.

## Rules
1. An original is removed only after its copy was checked, or after it is in Trash.
2. Clean Share works on a copy and never changes the original.
3. Pictures and file names from other apps are untrusted. Limits stop a damaged file from crashing the app.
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
Use [private vulnerability reporting](https://github.com/GoreeCloud/gallery/security/advisories/new). Please do not open a public issue for a security problem.

| Document control | Value |
| --- | --- |
| Status | Planning |
| Internal document revision | rev.1 |
| External document version | 1.0.0 |
| Last edited | 2026-12-25T16:01:33+00:00 |
