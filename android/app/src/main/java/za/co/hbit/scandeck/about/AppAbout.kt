package za.co.hbit.scandeck.about

import za.co.hbit.about.AboutApp
import za.co.hbit.about.LicenceGroup
import za.co.hbit.about.LicenceLink
import za.co.hbit.about.Library
import za.co.hbit.about.Release
import za.co.hbit.scandeck.R

/**
 * ScanDeck's part of the shared About page. The page itself, and everything that is the same in
 * every app, is in the AboutKit project (../AboutKit); change it there, not here.
 */
val AppAbout = AboutApp(
    name = "ScanDeck",
    glyph = "▤",
    supportLine = "If ScanDeck saved you a trip to the scanner, a small gift keeps these apps free.",
    // Newest first. Add a Release at the top with every version bump.
    changelog = listOf(
        Release(
            "1.1.1", "December 2026", "Hardus Bouwer",
            listOf("A new About page, with links to my other free apps and their source code on GitHub"),
        ),
        Release(
            "1.1", "December 2026", "Hardus Bouwer",
            listOf(
                "Joins a long slip scanned in overlapping sections into one picture; sections it can't line up are kept whole",
                "Slips archive: the text of archived slips is read on the phone, so you can search by shop, item or amount",
                "Warranties: keep track of what you bought, when the warranty ends, and the slip that proves it",
            ),
        ),
        Release(
            "1.0", "December 2026", "Hardus Bouwer",
            listOf(
                "Scans pages and receipts with the camera, or from a picture in your gallery",
                "Finds the edges, flattens the page and crops it",
                "Receipt style: removes shadows and darkens faded print",
                "Saves a PDF and pictures on your phone, and shares them",
                "Keeps your scans in a list you can search, rename and delete from",
                "English and Afrikaans",
            ),
        ),
    ),
    // Every library in the release build. Check with
    // `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`.
    licences = listOf(
        LicenceGroup(
            "It's built on these open-source libraries, under the Apache License 2.0 unless noted:",
            listOf(
                Library("Jetpack Compose UI, Foundation and Animation", "Google (AndroidX)", "1.12.1"),
                Library("Compose Material 3", "Google (AndroidX)", "1.4.0"),
                Library("AndroidX Core", "Google (AndroidX)", "1.19.1"),
                Library("AndroidX Activity", "Google (AndroidX)", "1.13.0"),
                Library("AndroidX AppCompat", "Google (AndroidX)", "1.8.0"),
                Library("AndroidX Lifecycle and ViewModel", "Google (AndroidX)", "2.11.0"),
                Library("AndroidX Room and SQLite", "Google (AndroidX)", "2.8.5"),
                Library("AndroidX DataStore", "Google (AndroidX)", "1.3.0"),
                Library("AndroidX ExifInterface", "Google (AndroidX)", "1.0.0"),
                Library("AndroidX SavedState, Emoji2, Window and other AndroidX support libraries", "Google (AndroidX)", "BOM 2026.09.00"),
                Library("Material Symbols (icons)", "Google", ""),
                Library("DataTransport", "Google", "2.3.3"),
                Library("Firebase components and encoders", "Google", ""),
                Library("Kotlin standard library", "JetBrains", "2.4.21"),
                Library("Kotlin coroutines", "JetBrains", "1.9.0"),
                Library("Kotlin serialization core", "JetBrains", "1.7.3"),
                Library("Kotlin atomicfu", "JetBrains", "0.28.0"),
                Library("Okio", "Square", "3.17.0"),
                Library("JetBrains Java annotations", "JetBrains", "23.0.0"),
                Library("JSpecify annotations", "JSpecify", "1.0.0"),
                Library("javax.inject annotations", "JSR-330 Expert Group", "1"),
                Library("Guava ListenableFuture", "Google", "1.0"),
                Library("Protocol Buffers (inside DataStore)", "Google · BSD 3-Clause License", ""),
            ),
            listOf(
                LicenceLink.APACHE,
                LicenceLink("Read the BSD 3-Clause License", text = R.raw.bsd_3_clause_protobuf, title = "BSD 3-Clause License"),
            ),
        ),
        LicenceGroup(
            "It also uses these libraries from Google, which are not open source and come under Google's terms:",
            listOf(
                Library("ML Kit Document Scanner", "ML Kit Terms of Service", "16.0.0"),
                Library("ML Kit Text Recognition (Latin, on the phone)", "ML Kit Terms of Service", "16.0.1"),
                Library("ML Kit common, vision common and image", "ML Kit Terms of Service", "18.11.0"),
                Library("Google Play services (base, basement, tasks)", "Android Software Development Kit License", "18.11.1"),
            ),
            listOf(LicenceLink.ML_KIT, LicenceLink.ANDROID_SDK),
        ),
    ),
)
