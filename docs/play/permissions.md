# Play Console permission declarations

Paste-ready text. Play reviews these manually; keep answers factual.

## MANAGE_EXTERNAL_STORAGE (All files access)
Core purpose category: **File management / storage cleaner** (file manager and storage cleanup app).

Declaration text:
> Purge is a storage cleaner. Its core feature is to scan the whole shared storage to find junk files, empty folders, duplicate files, large files, old downloads, similar photos and leftover APKs, to show a per-folder size map, and to let the user preview, move, copy, rename and delete files anywhere in shared storage. This cannot work with the Storage Access Framework or MediaStore alone: junk (.thumbnails, partial downloads, temp files), empty folders and non-media files in arbitrary folders are not exposed by MediaStore, and per-folder size analysis needs recursive access to all directories. Files are processed on the device only. Deleted files go to an in-app trash first. Nothing is uploaded.

Video demo should show: permission screen, a scan, the folder map, previewing a file, deleting to trash.

## QUERY_ALL_PACKAGES
Core purpose: **Device storage management** (list every installed app with its size so the user can free space).
> Purge lists all installed apps with their app, data and cache sizes and the last time each was used, so the user can find apps that take up space or are unused and uninstall them. Package visibility queries for specific packages cannot do this because the purpose is to enumerate every installed app. The list stays on the device.

## REQUEST_DELETE_PACKAGES
> Used to start the system uninstall dialog for an app the user selected in the apps list. Android asks for confirmation each time.

## PACKAGE_USAGE_STATS
> Optional. Used with StorageStatsManager to show each app's size and the last time it was used (to flag unused apps). Granted by the user in system settings; the app works without it. Data stays on the device.

## REQUEST_INSTALL_PACKAGES
**Not allowed on Play.** Play policy forbids apps from updating themselves outside Google Play. Ship the Play build with the `play` build type (see checklist.md): it removes this permission and the INTERNET permission and turns the updater off (`BuildConfig.SELF_UPDATE = false`). Do not declare it.

## POST_NOTIFICATIONS, RECEIVE_BOOT_COMPLETED
> Optional daily reminder (low storage or 7 days since last clean). Off unless the user turns it on. RECEIVE_BOOT_COMPLETED re-schedules that job after a reboot.
