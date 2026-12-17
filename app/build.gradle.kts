plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.purge.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.purge.mobile"
        minSdk = 30 // Android 11: All files access + system "clear all app caches" dialog
        targetSdk = 35
        versionCode = 6
        versionName = "0.6"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // shortcut: signed with the debug key so releases install over earlier ones; add a release keystore before Play.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    // Already pulled in by activity; declared because FileProvider is used directly.
    implementation("androidx.core:core:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
