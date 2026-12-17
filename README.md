# Purge Mobile

Android storage cleaner inspired by [Purge for macOS](https://github.com/jithin-sabu/purge-app).
Kotlin + Jetpack Compose, single activity, no third-party libraries.

## What it lists

| Tab | Rule | Label |
|---|---|---|
| Junk | files in `DCIM|Pictures|Movies|Music/.thumbnails`; `*.crdownload *.part *.partial *.tmp *.temp *.log` untouched > 1 day | Safe to clean |
| Empty folders | empty, non-hidden folders (never the standard top-level ones: DCIM, Download, …) | Safe to clean |
| APK files | `*.apk *.apks *.xapk *.apkm` | Check first |
| Old downloads | anything in `Download/` older than 90 days | Check first |
| Duplicates | files ≥ 1 MB with the same size and SHA-256; the oldest copy is kept and not listed | Check first |
| Large files | files ≥ 100 MB | Check first |
| Apps | user apps with app / data / cache size; Info, Uninstall (system dialog), "Clear all app caches" (system dialog) | — |

Overview shows used / free storage, total found, and total safe to clean.

## Safety

- Allowlist: a file no rule matches is never listed, so never deleted.
- Never entered: `Android/` (other apps' data, obb), hidden folders (except thumbnail caches), symlinks.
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
./gradlew testDebugUnitTest assembleDebug
adb install app/build/outputs/apk/debug/app-debug.apk
```
