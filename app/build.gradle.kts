plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose) // needed for the user interface
    alias(libs.plugins.kotlin.serialization) // turns our data into JSON and back
}

android {
    namespace = "de.andreasgiemza.turnus"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "de.andreasgiemza.turnus"
        minSdk = 26 // Android 8.0
        targetSdk = 37
        versionCode = 5 // has to grow with every release, 1 to 4 were only for testing
        versionName = "1.0.0" // the version that users see
    }

    // Lists our languages in the Android settings. It finds them by itself in res/values-*.
    androidResources { generateLocaleConfig = true }

    // Releases are signed with a private key, which must never be part of the project. Its location
    // comes from ~/.gradle/gradle.properties on the computer of the developer, see README.md.
    val keystore = providers.gradleProperty("turnusKeystore").orNull
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storePassword = providers.gradleProperty("turnusKeystorePassword").get()
        keyAlias = "turnus"
        keyPassword = storePassword
    }

    buildTypes {
        // For development. It has its own id, so it can be installed next to the real app.
        debug { applicationIdSuffix = ".debug" }
        release {
            // Removes everything that is not used. This makes the app much smaller and faster.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.core.remoteviews)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}
