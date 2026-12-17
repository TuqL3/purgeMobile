# Google Play release checklist

Nothing here has been done; these are the owner's steps.

1. **Developer account**: play.google.com/console, one-time fee $25. Personal accounts created after Nov 2023 must run a closed test with 12+ testers for 14 days before production access. Identity verification is required.
2. **Build the AAB** (signed with the existing release key via `~/.gradle/gradle.properties`):
   ```sh
   ./gradlew bundlePlay          # Play build: no updater, no INTERNET / REQUEST_INSTALL_PACKAGES
   # -> app/build/outputs/bundle/play/app-play.aab
   ```
   `./gradlew bundleRelease` builds the direct (GitHub) variant at `app/build/outputs/bundle/release/app-release.aab`; do not upload that one to Play.
3. **Signing**: enroll in Play App Signing. Upload the AAB signed with the current key as the *upload key*, or let Play generate the app signing key. Keep `~/.purge-signing/purge-release.jks` backed up. Users who installed the GitHub APK cannot update to the Play build in place if Play re-signs with a different key; they must reinstall.
4. **Target SDK**: 35 now. Play requires the latest-1 level for new apps and updates each August; bump `targetSdk` then.
5. **Store listing**: `listing-vi.md` / `listing-en.md`, 512x512 icon, 1024x500 feature graphic, 2-8 phone screenshots (see `docs/*.png`).
6. **App content**: privacy policy URL (publish `privacy-policy.md`, e.g. via GitHub Pages), Data safety (`data-safety.md`), permission declarations (`permissions.md`, All files access needs a video), ads: none, target audience 18+ (not children), content rating questionnaire (utility app, no user content: expect Everyone).
7. **Testing**: internal test track first, then closed test, then production.
8. Package name `com.purge.mobile`, versionCode must increase for every upload (`app/build.gradle.kts`).

Risk: MANAGE_EXTERNAL_STORAGE approval is frequently rejected for apps Play does not consider a file manager / cleaner. Expect review rounds.
