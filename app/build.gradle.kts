plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.rm.kernel"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.rm.kernel"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        // The web client ID is not a secret (it is public in any Google sign-in
        // flow), but keeping it here means there is one place to change it.
        buildConfigField(
            "String",
            "GOOGLE_WEB_CLIENT_ID",
            "\"437188641847-hmen7mtaqnuh0ojha99shp2butas62n6.apps.googleusercontent.com\""
        )
        // Backend root (no trailing slash, no /api). Overridable in Settings.
        buildConfigField("String", "DEFAULT_BASE_URL", "\"https://self-khilafah.vercel.app\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes.add("META-INF/*")
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")

    // Glance (Jetpack Compose for App Widgets)
    implementation("androidx.glance:glance-appwidget:1.1.1")

    // Background refresh
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // Networking
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // JSON
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // --- Sign-in screen (Jetpack Compose) ---
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.2.1")
    // Only for pullRefresh (stable at this Compose version); Material3's own
    // pull-to-refresh is still experimental here.
    implementation("androidx.compose.material:material")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Token storage (DataStore -- EncryptedSharedPreferences is deprecated as of
    // security-crypto 1.1.0-alpha07; Android already encrypts app-sandboxed
    // storage at rest on API 26+, so plain DataStore is the current recommendation)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Navigation + lifecycle-aware state collection
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

    // Chrome Custom Tabs, for the "Open" button on items finished on the website
    implementation("androidx.browser:browser:1.8.0")

    // Encrypts the stored session token with a key held in the Android Keystore
    implementation("com.google.crypto.tink:tink-android:1.13.0")

    // Google Sign-In via Credential Manager
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // JVM unit tests
    testImplementation("junit:junit:4.13.2")
}
