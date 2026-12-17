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
| Releases are signed with the debug key in `~/.android/debug.keystore` on this Mac | Losing that file, or building on another machine, gives a different key: Android refuses the update and users must uninstall first. A release keystore fixes this |
| Update = browser download + manual install (no `REQUEST_INSTALL_PACKAGES`) | Users who don't open the download stay on the old version |
| `material-icons-extended` for ~25 icons instead of hand-written vectors | Debug APK is ~64 MB; release is ~1.8 MB after R8. If R8 is ever disabled, release grows the same way |
| Apps list shows preinstalled apps only if they have a launcher icon | Background-only system apps using lots of space are not shown |
| Interface strings are Vietnamese literals in the Kotlin code, not `strings.xml` | A second language means moving every string to resources first |
| Full scan enters hidden app folders but lists only files ≥ 50 MB and duplicates there, as *Check first* | An app may still need a large file in its hidden folder; the user decides, nothing there is pre-selected |
| In-app preview: images, video, audio, PDF, text; other types open in another app | Office documents and archives cannot be previewed in the app |
| Folder map deletes any ticked file or folder (recursive) except the volume, standard top-level folders and `Android/data`/`obb` | Ticking e.g. `DCIM/Camera` deletes every photo in it after one confirmation; there is no undo |
| Move / copy / rename use the same protection as hand delete (no protected folders, nothing into `Android/data`/`obb`); symlinks are not copied | A folder holding symlinks is copied without them |
| Cross-volume move = copy then delete, no resume | Interrupting it (app killed) leaves the source intact and a partial copy at the target |
