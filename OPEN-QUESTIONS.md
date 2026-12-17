# Open questions / assumptions

| Assumed | Breaks if wrong |
|---|---|
| Native Kotlin + Compose (not Flutter / React Native) | Rewrite of the UI layer; rules in `Scanner.kt` are plain Kotlin and port easily |
| minSdk 30 (Android 11+) | Android 10 and older cannot install it |
| Sideload / personal use, not Google Play | Play restricts `MANAGE_EXTERNAL_STORAGE` and `QUERY_ALL_PACKAGES` for cleaner apps; listing would likely be rejected |
| Permanent delete, no in-app trash | A wrong selection is unrecoverable; add a `.PurgeTrash` folder if undo is needed |
| Thresholds: large ≥ 100 MB, old downloads > 90 days, temp/log > 1 day, duplicates ≥ 1 MB | Lists too noisy or too empty; constants are at the top of `Rules` |
| `.log` files in shared storage are safe to delete | An app that reads its own old log from shared storage loses it |
| Other apps' caches cannot be cleared one by one on Android 11+ without root | Only the system "clear all caches" dialog and per-app Info screen are offered |
| Not covered from Purge-mac: scheduled cleaning, history, exclusions, sort options, search | Add if needed |
