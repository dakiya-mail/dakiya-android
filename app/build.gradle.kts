import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

/** What a file of settings says, or nothing when it is not there. */
fun settingsIn(file: File) = Properties().apply { if (file.isFile) file.inputStream().use { load(it) } }

// The release key is kept outside the project: local.properties says where its settings are (dakiya.signing=/path/keystore.properties,
// with storeFile, storePassword, keyAlias and keyPassword). Without it, a release build is signed as a debug one, for trying out.
val signing = settingsIn(rootProject.file("local.properties")).getProperty("dakiya.signing")?.let { path ->
    val file = File(path)
    // A key that was asked for and is missing stops the build: phones would refuse an update signed with another.
    require(file.isFile) { "dakiya.signing in local.properties names $path, which is not there." }
    settingsIn(file)
}

android {
    namespace = "email.dakiya.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "email.dakiya.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (signing != null) create("release") {
            storeFile = File(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (signing != null) "release" else "debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // The screen tests draw real screens on the JVM (Robolectric), with the app's resources.
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.13.1")
    // Applies the compiled-code profiles Compose ships with, also for an app installed outside the Play Store.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-process:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-sse:4.12.0")
    // Draws senders' logos (BIMI), which are SVG; Android has no SVG decoder of its own.
    implementation("com.caverock:androidsvg-aar:1.4")
    // Reads an email's HTML as a browser does, to take out what must not reach the page (ui/message/SafeMail.kt).
    implementation("org.jsoup:jsoup:1.24.1")
    // Wakes the app for notifications while it is closed. Started with the server's Firebase project, so no google-services.json.
    implementation("com.google.firebase:firebase-messaging:24.0.3")
    // Signing in again with a fingerprint or face: the password is kept behind a key only they unlock.
    implementation("androidx.biometric:biometric:1.1.0")
    // Fills the mail kept for reading offline in the background, on Wi-Fi and with the battery not low.
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("com.squareup.okhttp3:okhttp-tls:4.12.0")
    // Screen tests: each screen drawn, light and dark, so one that cannot even open fails here and not on a phone.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Downloads what the tests and the released app are built with, and nothing else, so that GitHub's checks can try again
// when a download fails (.github/workflows/checks.yml).
tasks.register("fetchLibraries") {
    val libraries = listOf("debugUnitTestRuntimeClasspath", "releaseRuntimeClasspath").map { name ->
        configurations.named(name).map { found ->
            found.incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }.files
        }
    }
    inputs.files(libraries)
    doLast { println("${inputs.files.files.size} libraries") }
}
