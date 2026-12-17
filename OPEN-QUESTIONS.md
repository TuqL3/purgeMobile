# Open questions / assumptions

| Assumed | Breaks if wrong |
|---|---|
| Native Kotlin + Compose (not Flutter / React Native) | Rewrite of the UI layer; rules in `Scanner.kt` are plain Kotlin and port easily |
| minSdk 30 (Android 11+) | Android 10 and older cannot install it |
| Sideload / personal use, not Google Play | Play restricts `MANAGE_EXTERNAL_STORAGE` and `QUERY_ALL_PACKAGES` for cleaner apps; listing would likely be rejected |
| Trash = `.PurgeTrash` on each volume, 7 days, then deleted at app start; *Safe to clean* items skip it | Trashed files still use space until purged; a junk item deleted by mistake cannot be restored |
| Thresholds: large ≥ 100 MB, old downloads > 90 days, temp/log > 1 day, duplicates ≥ 1 MB | Lists too noisy or too empty; constants are at the top of `Rules` |
| `.log` files in shared storage are safe to delete | An app that reads its own old log from shared storage loses it |
| Other apps' caches cannot be cleared one by one on Android 11+ without root | Only the system "clear all caches" dialog and per-app Info screen are offered |
| Exclusions are volume-relative ("Foo" excludes Foo on every volume) | Cannot exclude a folder on the SD card only |
| Reminder: daily JobScheduler job, low space = under 10% free on internal storage, "not cleaned" = 7 days | Phones that kill background jobs aggressively may skip days |
| Similar photos: same folder, within 2 minutes, dHash distance ≤ 10 of 64; keep the largest file | Two different shots of a plain wall may match; the larger file is not always the sharpest |
| Chat media: Zalo paths `Pictures/Zalo`, `DCIM/Zalo`, `Zalo/`; no WhatsApp Business | Zalo builds that save elsewhere are not covered |
| Unused apps: no usage record in 90 days counts as unused; usage-stats failure counts as used | An app used only in the background may show as unused |
| Partly failed delete or move: folder sizes stay as they were until the next rescan | A size in the folder map can be off after an error |
| A delete or move during a rescan only drops vanished paths from the rescan's result | Folder sizes can be a little high until the next rescan |
| Blur threshold 100 was calibrated on the emulator (sharp ~3000, heavy blur 54), not on real phone photos | Too low: misses soft photos; too high: smooth shots (sky, walls, night) get listed. Always *Check first* |
| Video compression: 720p H.264 ~2.5 Mbps, bilinear downscale, no HDR tone-mapping; tested on the emulator's software codecs only | Phone hardware encoders may fail or differ; 10-bit HDR comes out washed out |
| Languages: Vietnamese default, English; any other phone language gets Vietnamese | Users of other languages see Vietnamese |
| Resource strings are looked up by name at runtime (`Msg`); a typo shows the raw key | `LocalizationTest` checks literal keys only, not dynamic ones |
| Release key = copy of the old debug key, in `~/.purge-signing` with a strong password in `~/.gradle/gradle.properties` | Losing either file means no more updates for existing users; back them up |
| In-app update downloads the APK and opens the system installer (Android asks every time) | A user who declines the install stays on the old version |
| `material-icons-extended` for ~25 icons instead of hand-written vectors | Debug APK is ~64 MB; release is ~1.8 MB after R8. If R8 is ever disabled, release grows the same way |
| Apps list shows preinstalled apps only if they have a launcher icon | Background-only system apps using lots of space are not shown |
| Interface strings are Vietnamese literals in the Kotlin code, not `strings.xml` | A second language means moving every string to resources first |
| Full scan enters hidden app folders but lists only files ≥ 50 MB and duplicates there, as *Check first* | An app may still need a large file in its hidden folder; the user decides, nothing there is pre-selected |
| In-app preview: images, video, audio, PDF, text; other types open in another app | Office documents and archives cannot be previewed in the app |
| Folder map deletes any ticked file or folder (recursive) except the volume, standard top-level folders and `Android/data`/`obb` | Ticking e.g. `DCIM/Camera` deletes every photo in it after one confirmation; it goes to the trash for 7 days unless *Xóa vĩnh viễn* is ticked |
| Move / copy / rename use the same protection as hand delete (no protected folders, nothing into `Android/data`/`obb`); symlinks are not copied | A folder holding symlinks is copied without them |
| Cross-volume move = copy then delete, no resume | Interrupting it (app killed) leaves the source intact and a partial copy at the target |
| Crash log (`filesDir/crashes.txt`, ~200 KB, oldest dropped) holds time, app version, Android version, device model, thread and stack trace; stack traces can include file paths the code was handling | A path in an exception message may reveal a folder name; the user reads nothing before sharing, so a review of the text before sending may be wanted |
| Crash handler is installed in `MainActivity.onCreate`, not in an Application class | Crashes before the activity starts (e.g. the manifest provider/job service) are not logged |
| Play variant = `play` build type (`bundlePlay`), not a product flavor; it removes INTERNET and REQUEST_INSTALL_PACKAGES and sets `SELF_UPDATE=false` | If Play's reviewers want the update check kept, INTERNET must be restored |
| `docs/play/*` text and the policy are drafts; the privacy policy still needs a public URL | Play rejects the listing without one |
| Release workflow assumes the signing alias/passwords in secrets match the keystore and that `apksigner` exists in the runner's build-tools | The job fails closed (no publish) if not |
| Material 3 Expressive comes from `material3:1.5.0-alpha18` on Compose BOM 2026.06.01 (Compose 1.11.4); stable 1.4.0 hides the Expressive APIs and alpha19+/BOM 2026.08+ need compileSdk 37 + AGP 9.1 | Alpha API can change or misbehave; moving to stable Expressive means bumping AGP/compileSdk first |
| Lint check `NullSafeMutableLiveData` disabled: the lifecycle lint jar pulled by Compose 1.11 crashes AGP 8.7's lint | Only matters if LiveData is ever used; drop the line after an AGP upgrade |
| `lottie-compose` excluded `androidx.appcompat` (only the View-based `LottieAnimationView` needs it); checked on the emulator that all three animations load and draw | A future Lottie that touches AppCompat from Compose would crash with NoClassDefFoundError; remove the exclude then |
| Lottie mapping: scan (loop) replaces the radar on the home card and the list empty state; "clean" plays in the result card for delete/purge; "done" plays in the result card for move/copy/restore and on the home card after cleaning. The "nothing to clean" (tidy) state keeps its static icon | If the owner wanted "done" in every success card or on the tidy state, swap the resource in `DeleteToast` / `CleanCard` |
| Lottie JSONs are generated by a throwaway script (not in the repo), shapes hand-placed on a 200×200 canvas | Editing the animations means editing JSON by hand or rewriting the script |
