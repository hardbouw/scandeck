# ScanDeck

Document and receipt scanner for Android (Kotlin, Jetpack Compose). Personal app, sideloaded only.

## Rules
- One branch, `main`. Commit directly: no PRs, **no GitHub Actions**. Everything builds locally.
- No signing keys or passwords in git. They live in the git-ignored `android/local.properties`.
- Install with adb only. There is no Play Store listing and no update server.
- The app has no INTERNET, CAMERA or storage permission. Keep it that way.
- The scanned original is never modified, nothing is silently discarded, and the app never overwrites
  or deletes a file it did not create in that same action.
- `clean/`, `pdf/`, `join/` and `library/SlipRules.kt` have no Android imports, so they run as JVM unit tests.
- No hard-coded UI text (`values/` and `values-af/`), except inside the shared About code.

## Layout
- `android/` Gradle project, one module `app`.
- `scripts/build-apk.sh` builds the signed release.
- `releases/android/` the released APKs (the only APKs in git).

## Build
```bash
scripts/build-apk.sh
```
```bash
scripts/build-apk.sh --install
```
Unit tests (filter samples are written to `android/app/filter-samples/`):
```bash
cd android && ./gradlew testDebugUnitTest
```
Device tests (emulator only: they install a debug build, which can't replace the release app):
```bash
cd android && ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```
`versionCode` is the commit count (`SCANDECK_VERSION_CODE` overrides it).

## Gotchas
- R8 strips the constructors of ML Kit's component registrars, so the release build crashes on Scan
  without `android/app/proguard-rules.pro`. Always test the signed release APK, not only debug.
- The About page comes from the shared AboutKit project (`../AboutKit`, its own repo), built in as the
  `:about` module. This app only fills in `about/AppAbout.kt` (name, glyph, support line, changelog,
  libraries) and describes itself to the other apps in `about-app.json` + `about-icon.png` at the
  repo root. The page takes its colours from the app's MaterialTheme. To change anything else on
  the About page (wording, contact details, layout), work in `../AboutKit` (see its CLAUDE.md);
  never copy its code into this app.
- Text recognition is the bundled ML Kit model (works offline, no Play services download). The
  Play-services variant crashed natively (SIGILL in TFLite) on the arm64 emulator. The bundled model
  is why `abiFilters` is arm64-v8a only; without it the APK is about 47 MB.
- Slip joining only cuts where a straight (affine) placement fits the overlap; a section the scanner
  bent differently is kept whole and the user is told. Never relax this into guessing a seam.
  `src/test/resources/join/` holds a real scanner pair to test against.
- Database v2 (`MIGRATION_1_2`): adding a column or table needs a new migration and a schema in `schemas/`.

## Release checklist (from the About export, section 7)
- [ ] `versionCode` and `versionName` bumped.
- [ ] New `Release` at the top of the changelog (`about/AppAbout.kt`), with the credit line
      (who asked for or reported it) and plain-language bullets.
- [ ] Libraries list still matches the release build
      (`./gradlew :app:dependencies --configuration releaseRuntimeClasspath`).
- [ ] `about-app.json` still describes this app (it's shown in all the other apps).
- [ ] APK named `<App name> <version>.apk`.

## Reference projects (read-only: copy from them, never change them)
- `../DroidDeck`: signing and build script.
- `../Disk Space App/android`: Gradle, AGP, Kotlin and Compose BOM versions.
