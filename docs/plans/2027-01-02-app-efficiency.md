# App efficiency fixes (no server changes)

Goal: stop the phone doing work it doesn't need to. Found by reading the code, not measured.

Run from `android/` (Bash):
`export JAVA_HOME="$USERPROFILE/.jdks/jbr-21.0.11" APP_VERSION_CODE=110 && ./gradlew testDebugUnitTest -q`

- [x] 1. Recap and reminder use the saved user ID; ask the server only if none is saved.
      Check: `UserIdTest`.
- [x] 2. Compete and Guilds tabs load when opened, not when the app starts. The create screen
      loads the guild list itself. No "No guilds yet" card before the first load.
      Check: `StartupLoadTest`.
- [x] 3. Home card asks for the featured challenge once per change, and again on coming back.
      Check: `HomeDetailTest`.
- [x] 4. Background sync sends health data but no longer reloads the dashboard.
      Check: `HealthSyncWorkerTest`.
- [x] 5. The release workflow publishes a release build, signed as before. Code shrinking stays off.
      Check: `./gradlew assembleRelease`, then the user tries the APK on a phone or emulator.
- [x] 6. All unit tests pass.

## Changes from the plan
- 3: also asks again after a health sync that added records, as the card may have loaded first.
- 5: without the stable key the release build is signed with the debug key, so it can still be
  installed. Checked on the emulator: it installs and starts. The screens were not clicked through.
- Added on request: the "Synced N new records" / "Up to date" pop-up on Home is gone (errors
  still show). The recap's day starts playing only once its card has fully slid up.
