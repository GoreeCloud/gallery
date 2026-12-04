# Annotation recovery foundation

Developer candidate, not a user-facing backup feature. No settings entry, file-picker integration, import execution, persistent store mutation or automatic backup is provided by this increment.

The envelope uses standard JCA PBKDF2-HMAC-SHA256 (600000 iterations, random 128-bit salt), AES-256-GCM (random 96-bit nonce, 128-bit authentication tag), authenticated version header GCANNO01, bounded 8 MiB plaintext, canonical versioned annotation records and a 12–256 character passphrase. Passphrase entropy depends on owner choice; caller must clear mutable passphrase and perform work off the UI thread. No plaintext file should be created. JVM memory erasure cannot be guaranteed. Format is not interoperable with other backup products. No cryptographic review or Android runtime verification yet.

Export helper accepts only caller-provided current visible authorized snapshot. Import planner requires exact URI and existing metadata fingerprint match, refuses conflicting local records and capacity overflow, never writes or changes original media. No cross-device URI remapping. Hidden/archived/stale or inaccessible annotations are excluded when caller scopes snapshot. No claim that this is a complete backup of all organizational data.

Before any UI integration: explicit owner file choice, bounded stream input, passphrase confirmation and clear warnings, background work, revalidate current access at export and import commit, conflict/skip preview, atomic durable write/readback, cancellation and wrong-password tests, independent format/security review, restore qualification and recovery documentation. No live data accessed.
