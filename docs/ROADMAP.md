# Roadmap

Goal: a reliable, native, local-first Android gallery suitable for everyday family media, without advertising or mandatory cloud accounts.

| Phase | Status | Gate |
| --- | --- | --- |
| Foundation (0.1.x) | Developer preview | Timeline, viewer, album identity, local permissions, original-safe editing, trash/restore, duplicate review |
| Editor refinement | In progress | PR #10 integrated after hosted CI; 0.1.11-dev viewer refinement merged after CI; 0.1.12-dev history/backup merged; 0.1.13-dev media engine merged; 0.1.14-dev visual correction candidate; visual acceptance failed and physical review pending |
| Qualification | Open | Mosaic Stack visual approval and central source complete; 0.1.10-dev native source and exact-head CI passed; 0.1.10-dev debug APK package verified locally; future artifacts must be verified individually; physical Android synthetic-media tests; accessibility, performance and visual fidelity |
| Integration | Open | Applicable UI, Mesh, Identity, GoreeShield and Wardveil contracts; no forced online dependency |
| Release preparation | Open | License/notices, exact source and artifact verification, signing custody, upgrade/rollback, release notes |
| Stable | Not accepted | All applicable gates with evidence and founder acceptance where required |

No release date is assigned. Preserve existing working gallery until replacement is qualified. Source and hosted CI are authoritative; do not treat an APK assembly as device or release acceptance.

## Immediate correction priority
Founder device feedback Dec 4, 2026: praised the new glyphs as amazing/high quality; retain exact Photos/Albums/Favorites glyph resources, labeled combination, and current visual direction (not full VFS approval). Requested album deletion, Settings bottom destination, rounded Photos thumbnails by default with settings option, less top whitespace. 0.1.15-dev candidate adds fourth Settings destination using pinned gear and filled derivative; persistent Square/Rounded (8dp default)/Extra rounded (14dp) preference on Photos only; compact 48dp minimum header with single title and count/density in overflow, tighter day sections. Album deletion via tile overflow or album detail overflow requires full photo/video access, Android 11+, exact volume/path identity, full unfiltered album plan (up to 2000 entries), explicit app confirmation, fresh complete media requery and exact membership/metadata match before Android system trash prompt. No permanent deletion, no automatic permission changes, no removal of non-media folder contents; restore via Recently deleted where Android permits. Large albums require smaller explicit selections, partial access disables album action. No actual deletion of user's personal media during QA. Three JVM tests added; exact native CI, local build and runtime validation pending.
