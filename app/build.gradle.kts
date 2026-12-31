plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.submail.vault"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.submail.vault"
        minSdk = 28 // Android 9+ required for StrongBox Keymaster & setUnlockedDeviceRequired
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // Inject your Google Cloud Android OAuth Client ID via local.properties:
        // oauth.client.id=YOUR_CLIENT_ID.apps.googleusercontent.com
        val clientId = project.findProperty("oauth.client.id")?.toString() ?: ""
        buildConfigField("String", "GOOGLE_OAUTH_CLIENT_ID", "\"$clientId\"")
        buildConfigField("String", "OAUTH_REDIRECT_URI", "\"com.submail.vault:/oauth2redirect\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // OAuth 2.0 Auth Tab (zero Play Services / zero AccountManager)
    implementation(libs.androidx.browser)

    // Hardened WebView + Biometric Vault Gate
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.biometric)

    // StrongBox-wrapped Tink StreamingAead + DataStore
    implementation(libs.androidx.datastore)
    implementation(libs.google.tink.android)

    // Encrypted Offline Room DB (SQLCipher)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)

    // Gmail REST API Client
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    // Single-pass HTML sanitizer
    implementation(libs.jsoup)

    testImplementation(libs.junit)
}
