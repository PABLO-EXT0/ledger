plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.daygroups.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.daygroups.app"
        minSdk = 26
        targetSdk = 35
        versionCode = (findProperty("ledgerVersionCode") as String?)?.toInt() ?: 1
        versionName = "2.0.1"
    }
    signingConfigs {
        // CI passes the release key through env vars; locally this block is skipped and release falls back to debug.
        System.getenv("LEDGER_KEYSTORE")?.let { ks ->
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("LEDGER_KEY_PASSWORD")
                keyAlias = "ledger"
                keyPassword = System.getenv("LEDGER_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".dev"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    // A call newer than minSdk throws an Error on old phones; CI fails on any.
    lint { checkOnly += "NewApi" }
}

// Room writes each database version's schema here; the migration test reads them.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Installs the pre-compiled (baseline) profiles that Compose and AndroidX ship, for faster cold start.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    implementation("androidx.webkit:webkit:1.12.1") // serves the start screens from the app's own assets

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1") // runs backup import and export against a real Room database
    testImplementation("org.json:json:20240303") // real org.json for the feed test; Android's is a stub on the JVM
    testImplementation("org.xerial:sqlite-jdbc:3.46.1.3") // runs the Room migrations in a JVM test
}
