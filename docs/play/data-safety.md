# Data safety form answers

## Play build (`play` build type)
- Does the app collect or share any required user data types? **No.**
- Data collected: **none**. Data shared: **none**.
- The app has no INTERNET permission, so nothing can leave the device.
- Data encrypted in transit: not applicable (no transfer).
- Users can request data deletion: not applicable (nothing is stored remotely). Local data (history, trash, settings, crash log) is removed on uninstall; the crash log can also be cleared in Settings.
- Crash log: stored locally in the app's private storage, shared only if the user taps "Gửi báo lỗi" and picks an app. Not collected by the developer, so it is not declared.

## Direct build (GitHub release APK, not on Play)
The only network call is the update check: a GET to `api.github.com/repos/TuqL3/purgeMobile/releases/latest` and the APK download. No identifiers or user data are sent beyond what any HTTPS request exposes (IP address, to GitHub). Not relevant to the Play form.

## Content processed on device only
File names, sizes, folder structure, installed app list and app sizes, usage stats (last used time), photo hashes for similar-photo detection. None is transmitted.
