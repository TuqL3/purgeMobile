# Purge Mobile

Android storage cleaner inspired by [Purge for macOS](https://github.com/jithin-sabu/purge-app).
Kotlin + Jetpack Compose, single activity. Only AndroidX libraries.

| Home | Junk | Duplicates | Apps |
|---|---|---|---|
| <img src="docs/home.png" width="200"> | <img src="docs/junk.png" width="200"> | <img src="docs/duplicates.png" width="200"> | <img src="docs/apps.png" width="200"> |

| Confirm | APK files | Dark mode | First launch |
|---|---|---|---|
| <img src="docs/confirm.png" width="200"> | <img src="docs/apk.png" width="200"> | <img src="docs/home-dark.png" width="200"> | <img src="docs/permission.png" width="200"> |

Screenshots are from an Android 15 emulator with sample files.

## What it lists

| Tab | Rule | Label |
|---|---|---|
| Junk | files in `DCIM|Pictures|Movies|Music/.thumbnails` (never `.nomedia`); `*.crdownload *.part *.partial *.tmp *.temp *.log` untouched > 1 day | Safe to clean |
| Empty folders | empty, non-hidden folders (never the standard top-level ones: DCIM, Download, …) | Safe to clean |
| APK files | `*.apk *.apks *.xapk *.apkm` | Check first |
| Old downloads | anything in `Download/` older than 90 days | Check first |
| Duplicates | files ≥ 1 MB with the same size and SHA-256; the oldest copy is kept and not listed | Check first |
| Large files | files ≥ 100 MB | Check first |
| Apps | user apps and launcher-visible preinstalled apps, with icon and app / data / cache size; Info, Uninstall (user apps only, system dialog), "Clear all app caches" (system dialog) | — |

Home shows a storage ring (used / found to review / free), the total safe to clean with a one-tap
"Clean safe items", and one card per category. Rows show real previews: image and video thumbnails,
album art, and the icon inside each APK.

## Safety

- Allowlist: a file no rule matches is never listed, so never deleted.
- Never entered: `Android/` (other apps' data, obb), hidden folders (except thumbnail caches), symlinks.
- Never listed: hidden files (except thumbnail cache files), `.nomedia`, hidden or standard top-level folders.
- Every delete re-checks: path still inside storage root, reachable by the scanner, not a standard folder,
  file size unchanged since the scan, empty folder still empty, and a duplicate's kept copy still exists
  and is not in the same batch.
- "Select safe" selects only *Safe to clean* items. Nothing is deleted without a confirmation dialog.
- Deletes are permanent: shared storage has no trash on Android.

## Permissions

- All files access (`MANAGE_EXTERNAL_STORAGE`): required, scanning.
- Usage access (`PACKAGE_USAGE_STATS`): optional, app sizes.
- `QUERY_ALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`: app list and uninstall.

## Build

Requires JDK 17 and the Android SDK (platform 35). Open in Android Studio, or:

```sh
gradle wrapper --gradle-version 8.11.1   # once, creates ./gradlew
./gradlew testDebugUnitTest assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

The release build is shrunk with R8 (about 1.8 MB) and, for now, signed with the local debug key.

## Updates

On launch the app reads `https://api.github.com/repos/TuqL3/purgeMobile/releases/latest`. If the tag is newer
than `versionName`, a banner offers **Update**, which opens the release's `.apk` in the browser; the user taps
the download to install it over the old version.

To publish a version: bump `versionCode` and `versionName` in `app/build.gradle.kts`, build, then
`gh release create v<versionName> <apk>`. The APK must be signed with the same key as the installed one,
or Android refuses the update.
