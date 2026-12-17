# Purge Mobile

Android storage cleaner
<img src="docs/logo.png" width="96" align="right">

Kotlin + Jetpack Compose, single activity. Only AndroidX libraries. The interface is in Vietnamese.

| Home | Junk | Duplicates | Apps |
|---|---|---|---|
| <img src="docs/home.png" width="200"> | <img src="docs/junk.png" width="200"> | <img src="docs/duplicates.png" width="200"> | <img src="docs/apps.png" width="200"> |

| Preview before deleting | Confirm | After cleaning | Dark mode |
|---|---|---|---|
| <img src="docs/preview.png" width="200"> | <img src="docs/confirm.png" width="200"> | <img src="docs/freed.png" width="200"> | <img src="docs/home-dark.png" width="200"> |

| All folders | Move / copy | PDF preview |
|---|---|---|
| <img src="docs/folders.png" width="200"> | <img src="docs/move.png" width="200"> | <img src="docs/preview-pdf.png" width="200"> |

Screenshots are from an Android 15 emulator with sample files.

## What it lists

| Tab | Rule | Label |
|---|---|---|
| Junk | files in any `.thumbnails` folder (never `.nomedia` or other dot-file markers, except `.thumbdata*`); `.pending-*` saves, `*.crdownload *.part *.partial *.tmp *.temp *.log` untouched > 1 day | Safe to clean |
| Empty folders | folders with nothing inside but other empty folders, listed at the topmost one so one clean removes the whole tree; never hidden folders, folders holding a hidden or locked folder, or the standard top-level ones (DCIM, Download, …) | Safe to clean |
| Gallery trash | `.trashed-*` files: items deleted in the gallery, removed by Android within 30 days | Check first |
| APK files | `*.apk *.apks *.xapk *.apkm` | Check first |
| Old downloads | anything in `Download/` older than 90 days | Check first |
| Duplicates | files ≥ 100 KB with the same size, same first 64 KB, then same SHA-256; the oldest copy is kept and not listed | Check first |
| Large files | files ≥ 50 MB, including inside hidden app folders | Check first |
| Chat media | WhatsApp (`Android/media/com.whatsapp/…/Media`, legacy `WhatsApp/Media`), Telegram, Zalo (`Pictures/Zalo`, `DCIM/Zalo`, `Zalo`) files older than 30 days; never `.Statuses` or other hidden folders | Check first |
| Similar photos | photos in the same `DCIM/` or `Pictures/` folder taken within 2 minutes of each other with a near-identical 64-bit dHash; the largest of each group is kept and not listed | Check first |
| Apps | user apps and launcher-visible preinstalled apps, with icon and app / data / cache size; Info, Uninstall (user apps only, system dialog), "Clear all app caches" (system dialog); filter *Lâu không dùng*: user apps not opened for 30+ days (needs usage access) | — |

The scan covers every mounted volume (internal storage, SD cards, USB drives) and every folder on them,
hidden ones and `Android/media` included (WhatsApp, Telegram and others keep media there since Android 11).
Only `Android/data` and `Android/obb` are skipped: Android 11+ blocks them for every app.
In hidden app folders only large files and duplicates are listed, always as *Check first*; a duplicate
keeps the visible copy over one inside a hidden folder.

**All folders** shows every folder with its size, largest first, hidden ones included, and opens any file.
Any file or folder there can be ticked and deleted by hand (a folder with everything inside), except the
volume itself and the standard top-level folders (DCIM, Download, Pictures, Android…), which are shown as
protected. Symlinks are removed, never followed.

The folder map can **search** names in the current folder and everything below it (accents, case, `_`, `-` and
`.` ignored, so "bao cao" finds `Báo_cáo.txt`), **sort** by size / name / newest, and **create a folder**.

Ticked items can also be **moved**, **copied** or **renamed** (one item). Move and copy open a destination
chooser: folders only, shortcuts to Download / Documents / Pictures / DCIM / Music / Movies, the current
path with a way up, and *Tạo thư mục*; then *Di chuyển vào đây* / *Sao chép vào đây*. A taken name gets " (1)", a folder
never goes into itself, and a move to another volume copies first and deletes the source only after every
byte arrived. Ticks and each folder's scroll position survive going in and out of folders.

**App caches:** Android 8+ lets only system apps clear the cache *inside* other apps. The *Xóa* button
opens the system dialog, which empties caches in shared storage (`Android/data/*/cache`) and reports what
was freed; each app row has *Xóa cache*, which opens that app's settings to clear the rest.

Files preview inside the app: images (pinch / double-tap zoom), video and audio with a seek bar, PDF pages,
and text or log files (first 200 K characters). Tap a thumbnail to preview, or a row for its details
(folder, date, type, the copy a duplicate matches, whether an APK's app is installed). A listed file can
be selected for deletion from the preview, including any file opened from the folder map.

**Trash:** files the user deletes (*Check first* items and anything ticked in the folder map) go to a hidden
`.PurgeTrash` folder on their own volume, so the move is instant. They can be restored from *Thùng rác* (missing
folders are recreated, a taken name gets " (1)") or deleted for good; after 7 days they are deleted at app start.
*Safe to clean* items (junk, empty folders) are rebuildable and deleted for good. The confirmation has
*Xóa vĩnh viễn* to skip the trash. Space only counts as freed once an item leaves the trash.

**History** (*Lịch sử dọn*, from Trash or Settings) lists every clean, trash and purge, with the total freed.

**Settings:** excluded folders (never scanned, deleted, moved or renamed; chosen with a folder chooser), a
daily cleaning reminder (a notification when internal storage is under 10% free or nothing was cleaned for
7 days; at most one a day; asks for notification permission on Android 13+), the cleaning history and the version.

After a delete, move, copy, rename or restore the lists and folder sizes are updated in place; only *Quét lại*
rescans the whole device.

Home shows a storage ring (used / found to review / free), the total safe to clean with a one-tap
"Clean safe items", and one card per category. Rows show real previews: image and video thumbnails,
album art, and the icon inside each APK.

## Safety

- Allowlist: a file no rule matches is never listed, so never deleted by the category screens. Only the
  folder map deletes what the user ticks by hand, and it still refuses protected folders.
- Never entered: `Android/data`, `Android/obb`, symlinks.
- Never listed: hidden files (except thumbnail cache files), `.nomedia`, hidden or standard top-level folders,
  and small files inside hidden app folders. Nothing in a hidden folder is ever *Safe to clean*.
- Every delete re-checks: path still inside storage root, reachable by the scanner, not a standard folder,
  file size unchanged since the scan, empty folder still empty, and a duplicate's kept copy still exists
  and is not in the same batch.
- "Select safe" selects only *Safe to clean* items. Nothing is deleted without a confirmation dialog.
- Hand-picked and *Check first* deletes go to Purge's own trash for 7 days unless *Xóa vĩnh viễn* is ticked;
  `.PurgeTrash` is never scanned, listed in the folder map, or a move / copy target.
- Excluded folders are blocked in the one rule every scan, delete, move and rename goes through.

## Permissions

- All files access (`MANAGE_EXTERNAL_STORAGE`): required, scanning.
- Usage access (`PACKAGE_USAGE_STATS`): optional, app sizes.
- `QUERY_ALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`: app list and uninstall.
- `REQUEST_INSTALL_PACKAGES`, `INTERNET`: in-app updates.
- `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`: optional cleaning reminder (a daily persisted job).

## Build

Requires JDK 17 and the Android SDK (platform 35). Open in Android Studio, or:

```sh
gradle wrapper --gradle-version 8.11.1   # once, creates ./gradlew
./gradlew testDebugUnitTest assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

The release build is shrunk with R8. CI (`.github/workflows/ci.yml`) runs the unit tests and builds a debug
APK on every push.

### Signing

Releases are signed with `~/.purge-signing/purge-release.jks`, configured in `~/.gradle/gradle.properties`
(`PURGE_STORE_FILE`, `PURGE_STORE_PASSWORD`, `PURGE_KEY_ALIAS`, `PURGE_KEY_PASSWORD`). Neither is in the repo.
It holds the same key that signed every release so far (SHA-256 `F9:04:53:66:…:ED:AB`), so updates install
over older versions. **Back up both files together**: without them no update can be published to existing
users. Without those properties (CI, another machine) the release build falls back to the debug key.

## Updates

On launch the app reads `https://api.github.com/repos/TuqL3/purgeMobile/releases/latest`. If the tag is newer
than `versionName`, a banner offers **Update**: the app downloads the release's `.apk` with a progress bar,
checks it is a newer Purge, and opens Android's installer. The first time, Android asks to allow installs
from Purge; the update continues once that is allowed. Android always asks the user to confirm the install,
and refuses it if the APK is signed with a different key. From v0.3 on; v0.1 and v0.2 must update by hand.

To publish a version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, build, then
`gh release create v<versionName> <apk>`. The APK must be signed with the same key as the installed one,
or Android refuses the update.
