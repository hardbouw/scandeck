import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Signing follows DroidDeck/Toolify: values come from the git-ignored android/local.properties
// (or environment variables). The keystore itself never lives in this repo.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun propOrEnv(name: String): String? = localProps.getProperty(name) ?: System.getenv(name)

// Version code = number of commits, so every build installed over the last one is newer.
// No fallback: a build with version code 1 could not replace the installed app.
val gitCommitCount: Int? = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }.standardOutput.asText.get().trim().toInt()
}.getOrNull()
val scandeckVersionCode: Int = propOrEnv("SCANDECK_VERSION_CODE")?.toInt() ?: gitCommitCount
    ?: throw GradleException(
        "No version code: `git rev-list --count HEAD` failed and SCANDECK_VERSION_CODE is not set. " +
            "Build from a git checkout (scripts/build-apk.sh) or set SCANDECK_VERSION_CODE."
    )

android {
    namespace = "za.co.hbit.scandeck"
    compileSdk = 37

    defaultConfig {
        applicationId = "za.co.hbit.scandeck"
        minSdk = 29
        targetSdk = 37
        versionCode = scandeckVersionCode
        versionName = "1.1.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Every phone ScanDeck goes on is 64-bit ARM. The text reader's native code is ~10 MB per
        // ABI, so the others are left out.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    androidResources {
        localeFilters += listOf("en", "af")
    }

    signingConfigs {
        create("release") {
            val storeFilePath = propOrEnv("TOOLIFY_ANDROID_KEYSTORE_FILE")
            val storePassword = propOrEnv("TOOLIFY_ANDROID_KEYSTORE_PASSWORD")
            val keyAlias = propOrEnv("TOOLIFY_ANDROID_KEY_ALIAS")
            val keyPassword = propOrEnv("TOOLIFY_ANDROID_KEY_PASSWORD")
            if (!storeFilePath.isNullOrBlank() && !storePassword.isNullOrBlank() &&
                !keyAlias.isNullOrBlank() && !keyPassword.isNullOrBlank()
            ) {
                storeFile = file(storeFilePath)
                this.storePassword = storePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            } else if (gradle.startParameter.taskNames.any { it.contains("Release", ignoreCase = true) }) {
                throw GradleException(
                    "Release signing not configured. Set TOOLIFY_ANDROID_KEYSTORE_FILE/PASSWORD/KEY_ALIAS/KEY_PASSWORD " +
                        "in android/local.properties (see CLAUDE.md)."
                )
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation(project(":about"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.android.gms:play-services-base:18.11.1")
    // Text on slips, read on the phone. Bundled, not Play services' download: that one crashed
    // (SIGILL in its TensorFlow Lite) on the arm64 emulator, and this one needs no download at all.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
