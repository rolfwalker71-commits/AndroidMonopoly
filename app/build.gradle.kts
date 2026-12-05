import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Signierung aus keystore.properties (nicht im Repo), z. B.:
// storeFile=/Users/…/eidgenoss-release.jks, storePassword=…, keyAlias=eidgenoss, keyPassword=…
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Online-Spiel: GameHub-Server. Für Tests: ./gradlew assembleRelease -PhubUrl=ws://10.0.2.2:5467/ws
val hubUrl = (findProperty("hubUrl") as String?) ?: "wss://gamehub.rolfwalker.ch/ws"

// App-Update: neuestes GitHub-Release. Für Tests: -PupdateApi=http://10.0.2.2:8765/latest.json
val updateApi = (findProperty("updateApi") as String?)
    ?: "https://api.github.com/repos/rolfwalker71-commits/AndroidMonopoly/releases/latest"

android {
    namespace = "ch.rolfwalker.eidgenoss"
    compileSdk = 36

    defaultConfig {
        applicationId = "ch.rolfwalker.eidgenoss"
        minSdk = 26
        targetSdk = 36
        versionCode = 2026120501
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "HUB_URL", "\"$hubUrl\"")
        buildConfigField("String", "UPDATE_API", "\"$updateApi\"")
        // optionaler APP_KEY des Servers, nicht im Repo (hubKey=… in keystore.properties)
        buildConfigField("String", "HUB_KEY", "\"${keystoreProps.getProperty("hubKey", "")}\"")
        // unverschlüsselt nur für lokale Testserver (ws:// bzw. http://)
        manifestPlaceholders["cleartext"] = (hubUrl.startsWith("ws://") || updateApi.startsWith("http://")).toString()
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Nearby-Mehrspieler (WLAN/Bluetooth ohne Server)
    implementation("com.google.android.gms:play-services-nearby:19.3.0")

    // Online über den GameHub-Server (WebSocket)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Homescreen-Widget
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.glance:glance-material3:1.1.1")

    testImplementation("junit:junit:4.13.2")
}
