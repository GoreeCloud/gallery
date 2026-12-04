# Planned features

These are development priorities, not promised dates or existing capabilities.

| Priority | Work | Acceptance |
| --- | --- | --- |
| P0 | Official Mosaic Stack native qualification | Founder approval and canonical source complete; 0.1.10-dev source, hosted CI and local compiled APK resource verification passed; physical launcher acceptance remains; no installation before package verification |
| P0 | Device acceptance using synthetic media | Permission grant/revoke, selected-media changes, trash/restore, save-copy original hash, copy integrity, slideshow lifecycle and rotation on supported Android |
| P0 | Visual Fidelity Standard | Founder rejected 0.1.12-dev installed UI; visual correction is P0. Review candidate shell, permissions, populated timeline/album/viewer/editor, settings and menus against approved reference; matched synthetic screenshots, accessibility and zero generic cards required. |
| P1 | Large-library performance | 0.1.13-dev candidate provider cancellation and two-request thumbnail limit; measured scrolling/memory/cancellation with synthetic 1k/10k items; thresholds set against verified devices |
| P1 | Editor reliability | Verify cancellation, preview/save equivalence, candidate no-op gesture history regression tests, original preservation, low-memory behavior and transparent/animated media disclosures |
| P1 | Private album workflows | Evaluate explicitly authorized organization and metadata-safe sharing; do not add destructive cleanup by default |
| P2 | Optional private Mesh interoperability | Scoped consent, Identity authorization, Wardveil checks and offline independence; no automatic uploads |
| P2 | Release packaging | Rights and notices, versioning, signing custody, upgrade/rollback and reproducible evidence |

Hidden vault, facial recognition, cloud backup and full-resolution/RAW editing are not accepted commitments. Require privacy/security and capacity assessment before adding them.

## Founder device feedback
Founder device feedback Dec 4, 2026: praised the new glyphs as amazing/high quality; retain exact Photos/Albums/Favorites glyph resources, labeled combination, and current visual direction (not full VFS approval). Requested album deletion, Settings bottom destination, rounded Photos thumbnails by default with settings option, less top whitespace. 0.1.15-dev candidate adds fourth Settings destination using pinned gear and filled derivative; persistent Square/Rounded (8dp default)/Extra rounded (14dp) preference on Photos only; compact 48dp minimum header with single title and count/density in overflow, tighter day sections. Album deletion via tile overflow or album detail overflow requires full photo/video access, Android 11+, exact volume/path identity, full unfiltered album plan (up to 2000 entries), explicit app confirmation, fresh complete media requery and exact membership/metadata match before Android system trash prompt. No permanent deletion, no automatic permission changes, no removal of non-media folder contents; restore via Recently deleted where Android permits. Large albums require smaller explicit selections, partial access disables album action. No actual deletion of user's personal media during QA. Three JVM tests added; exact native CI, local build and runtime validation pending.
