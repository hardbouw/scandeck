# ScanDeck

Scan pages and receipts on your phone, keep slips searchable and track warranties, all offline.

## Description
ScanDeck scans pages and shop slips with the camera or from a picture, straightens and crops them, and saves a PDF and pictures on the phone. It can read the text of archived slips on the device so you can search by shop, item or amount, and it keeps warranties with the slip that proves the purchase. It is a free app for anyone who keeps paper receipts and documents. English and Afrikaans.

## Download
- [ScanDeck-1.1.1.apk](https://github.com/hardbouw/scandeck/releases/download/v1.1.1/ScanDeck-1.1.1.apk) (16 MB), from the [latest release](https://github.com/hardbouw/scandeck/releases/latest). Sideload it (see Deployment notes); needs Google Play services.

## Features
- **Scanning:** uses Google's ML Kit document scanner (Play services) to find the edges, flatten and crop each page, with gallery import allowed. A picture shared from another app can also be kept as a scan (its edges are not detected).
- **Styles:** Document, or Receipt, which removes shadows and darkens faded print. Before and after views, and a default style in settings.
- **Review and save:** name the scan, save a PDF to `Documents/ScanDeck` and pages as JPEG to `Pictures/ScanDeck` (PDF + JPEG, PDF only or JPEG only), share as PDF or images, or discard.
- **Library:** a searchable list of scans (name, pages, style) with rename, delete and save-to-phone-again. The scanned original is never modified.
- **Join into one long slip:** scan a long slip in overlapping sections and ScanDeck joins them into one picture. Sections that cannot be lined up are kept whole and you are told.
- **Slips archive:** keep a scan in the archive and its text is read on the phone (bundled ML Kit text recognition, no download), so you can search by shop, item or amount.
- **Warranties:** record what was bought, the shop, purchase date, warranty length in months and notes (serial number, claim details), link a slip as proof, and see days left or when it ended.
- **Settings:** default style, what Save puts on the phone, language (system, English or Afrikaans).
- **Privacy:** no permissions at all. `INTERNET` and `ACCESS_NETWORK_STATE` are removed in the manifest and there is no CAMERA or storage permission (the scanner is Play services' own screen; saving goes through MediaStore).

## Screenshots
<img src="docs/readme-images/01-review.png" alt="Reviewing a scanned receipt before saving" width="270"> <img src="docs/readme-images/02-slips.png" alt="The slips archive" width="270">

The receipt is a made-up example.

## Project structure
```
scandeck/
├── android/                 # Gradle project, one module (app)
│   └── app/
│       ├── build.gradle.kts # versions, signing, dependencies
│       ├── proguard-rules.pro # keeps ML Kit registrars (release crashes without it)
│       ├── schemas/         # Room schema exports (v1, v2)
│       └── src/main/java/za/co/hbit/scandeck/
│           ├── scan/        # Play services document scanner
│           ├── clean/       # receipt cleaning (pure Kotlin)
│           ├── join/        # slip joining (pure Kotlin)
│           ├── pdf/         # PDF writer (pure Kotlin)
│           ├── ocr/         # slip text recognition
│           ├── library/     # Room database, repository, rules, files
│           ├── export/      # saving and sharing
│           ├── settings/    # DataStore and settings popup
│           ├── about/       # About section shared with my other apps
│           └── ui/          # Compose screens and popups
├── releases/android/        # committed, signed release APKs
├── scripts/build-apk.sh     # builds the signed APK, optionally installs it
└── CLAUDE.md                # working notes
```

## Tech stack
- Kotlin 2.4.21, Android Gradle Plugin 9.5.1, Gradle 9.9.0
- Jetpack Compose (BOM 2026.09.00), Material 3, single activity
- Google Play services ML Kit document scanner 16.0.0 and Play services base 18.11.1
- ML Kit text recognition 16.0.1 (bundled model)
- Room 2.8.5 (KSP), DataStore Preferences 1.3.0
- minSdk 29 (Android 10), targetSdk and compileSdk 37; arm64-v8a only

## Build & run locally
Prerequisites: the Android SDK (API 37), a full JDK 17 to 21 (with `jlink`; the script looks for `openjdk@21`), and a phone with USB or wireless debugging for installing. With more than one device attached, set `ANDROID_SERIAL`.

The release key is never in the repo. It is read from `android/local.properties` (git-ignored) or from environment variables of the same names: `TOOLIFY_ANDROID_KEYSTORE_FILE`, `TOOLIFY_ANDROID_KEYSTORE_PASSWORD`, `TOOLIFY_ANDROID_KEY_ALIAS` and `TOOLIFY_ANDROID_KEY_PASSWORD`. A release build fails with a clear message if they are missing.

Build the signed release APK (also copies it to `releases/android/ScanDeck <version>.apk`):

```bash
scripts/build-apk.sh
```

Build and install on the connected phone (`adb install -r --user current`):

```bash
scripts/build-apk.sh --install
```

The script wraps `cd android && ./gradlew --no-daemon assembleRelease`, which writes `android/app/build/outputs/apk/release/app-release.apk`.

Run the JVM unit tests:

```bash
cd android && ./gradlew testDebugUnitTest
```

Device tests (emulator only, because they install a debug build that cannot replace the release app):

```bash
cd android && ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

The device tests need a running emulator or phone (not run for this README).

`versionCode` is the git commit count (override with `SCANDECK_VERSION_CODE`). Always test the signed release APK: without the ProGuard rules the release build crashes on Scan.

## Deployment notes
Sideloaded only: there is no Play Store listing and no update server. Allow installing from unknown sources on the phone and open the APK from `releases/android/`, or install it with `adb install -r --user current "releases/android/ScanDeck <version>.apk"`. The scanner is Google Play services' own, so the phone needs Play services; it may be downloaded the first time you tap Scan, which needs a connection once.

## About
ScanDeck is a free app by Hardus Bouwer. If ScanDeck saved you a trip to the scanner, a small gift keeps these apps free.

- **Support my work:** a small gift keeps these apps free. Pay any amount with PayShap (ShapID `0723755590@fnb`), or e-mail for bank details.
- **Get in touch:** [apps@hbit.co.za](mailto:apps@hbit.co.za) · [hbit.co.za](https://hbit.co.za). Questions, ideas or a bug? No sign-up, it goes straight to me.
- **Built with Claude:** designed and directed by Hardus Bouwer; the code was written with Claude Code by Anthropic.
- **More apps:** Free: [Disk Scout](https://github.com/hardbouw/diskscout), [DroidDeck](https://github.com/hardbouw/droiddeck), [Photo Measure](https://github.com/hardbouw/photo-measure), [ImagePrinter](https://github.com/hardbouw/ImagePrinter), [PhotoMark](https://github.com/hardbouw/photomark), [ReaderDeck](https://github.com/hardbouw/readerdeck), [Sonoff Dashboard](https://github.com/hardbouw/sonoff-dashboard), [ScanDeck](https://github.com/hardbouw/scandeck), [CodeDeck](https://github.com/hardbouw/codedeck), [SpeedDeck](https://github.com/hardbouw/speeddeck), [Keyboard Cleaner](https://github.com/hardbouw/keyboard-cleaner), WatchDesk, YoutubeDeck. For businesses: ServiceDeck, Toolify, MailDeck.
- **Need a custom app?** [E-mail me](mailto:apps@hbit.co.za?subject=I%20need%20a%20custom%20app).
- **Changelog:** latest version 1.1.1 (December 2026).
  - The About page links to my other free apps and their source code on GitHub.
  - Joins a long slip scanned in overlapping sections into one picture; sections it cannot line up are kept whole.
  - Slips archive: the text of archived slips is read on the phone, so you can search by shop, item or amount.
  - Warranties: keep track of what you bought, when the warranty ends, and the slip that proves it.

## Licence
[MIT](LICENSE). The open-source libraries it uses keep their own licences, listed in the app's About section.

## Author
Hardus Bouwer ([hardbouw](https://github.com/hardbouw)).
