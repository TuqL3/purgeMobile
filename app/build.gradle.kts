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
        versionCode = 10
        versionName = "1.0"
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
        // Self-update off by default for Play: `play` build type = release minus the updater (see docs/play/checklist.md).
        all { buildConfigField("boolean", "SELF_UPDATE", "true") }
        create("play") {
            initWith(getByName("release")) // runs before the release block below, so repeat what it sets
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi"
    }
    // Lifecycle 2.9+ ships a lint check built for a newer lint than AGP 8.7's; it crashes lintVital. No LiveData here.
    lint { disable += "NullSafeMutableLiveData" }
}

dependencies {
    // Newest BOM that still builds on AGP 8.7 / compileSdk 35 (2026.08+ needs compileSdk 37 + AGP 9.1).
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    // Expressive APIs (MaterialExpressiveTheme, LoadingIndicator, wavy progress) are only public in 1.5 alphas;
    // alpha18 is the last one before minCompileSdk 37 / AGP 9.1.
    implementation("androidx.compose.material3:material3:1.5.0-alpha18")
    implementation("androidx.compose.material:material-icons-extended")
    // AppCompat is only for the View-based LottieAnimationView; Compose never touches it (~480 KB of APK).
    implementation("com.airbnb.android:lottie-compose:6.7.1") { exclude(group = "androidx.appcompat") }
    implementation("androidx.activity:activity-compose:1.9.3")
    // Already pulled in by activity; declared because FileProvider is used directly.
    implementation("androidx.core:core:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
