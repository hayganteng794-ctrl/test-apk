
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "id.ngewed.free"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.ngewed.free"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))

    // Android Compose
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    // WireGuard VPN
    implementation("com.wireguard.android:tunnel:1.0.20260102")

    // Muse AI Multi Clone - WebView
    implementation("androidx.webkit:webkit:1.9.0")

    // Java compatibility
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    // Debug tools
    debugImplementation("androidx.compose.ui:ui-tooling")
}
