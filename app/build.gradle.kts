plugins {
    alias(libs.plugins.android.application)
}

// Release signing comes from the environment (set by .github/workflows/release.yml); without it assembleRelease yields an unsigned APK.
val releaseKeystore = providers.environmentVariable("RELEASE_KEYSTORE").orNull

android {
    namespace = "com.google.android.apps.wellbeing"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    enableKotlin = false

    defaultConfig {
        // The Pixel Watch app looks for this package.
        applicationId = "com.google.android.apps.wellbeing"
        minSdk = 35
        targetSdk = 36
        // The manifest's versionCodeMajor puts this above any version the Pixel Watch app requires.
        versionCode = 5
        versionName = "1.2.1"
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            // Not minified: root runs RootModes by class name.
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.libsu.core)

    testImplementation(libs.junit)
}
