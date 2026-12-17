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
        versionCode = 9
        versionName = "0.9"
    }
    // Release key lives outside the repo (see README "Signing"); CI and other machines fall back to debug.
    val storeFile = providers.gradleProperty("PURGE_STORE_FILE").orNull
    signingConfigs {
        if (storeFile != null) create("release") {
            this.storeFile = file(storeFile)
            storePassword = providers.gradleProperty("PURGE_STORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("PURGE_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("PURGE_KEY_PASSWORD").get()
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
