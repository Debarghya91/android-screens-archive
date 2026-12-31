import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.paymentstraininghub.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.paymentstraininghub.lite"
        minSdk = 26
        targetSdk = 36
        // 3.0.0: DISTINCT package (com.paymentstraininghub.lite) so it
        // installs beside the old app instead of failing to replace it
        // (same-package upgrade never landed on the owner phone, which
        // kept opening the old native screens). Renders live website.
        versionCode = 10
        versionName = "3.0.0"
    }

    signingConfigs {
        // Sideload signing: persistent keystore, same certificate as
        // the delivered QA APKs, so this installs over 1.0.1 without
        // an uninstall. CI restores it from the repo secret.
        create("sideload") {
            val keystoreFile = rootDir.resolve("../persistent-sideload.keystore")
            require(keystoreFile.exists()) {
                "Missing persistent sideload keystore: $keystoreFile"
            }
            storeFile = keystoreFile
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val propsFile = rootDir.resolve("../release-signing.properties")
            val keystoreFile = rootDir.resolve("../upload-release.keystore")
            if (propsFile.exists() && keystoreFile.exists()) {
                val props = Properties()
                propsFile.inputStream().use { props.load(it) }
                storeFile = keystoreFile
                storePassword = props.getProperty("storePassword")
                keyAlias = "upload"
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("qa") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("sideload")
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
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// No dependencies. One Activity, platform WebView only: that is the
// whole lite app, so the APK stays well under 1 MB.
dependencies {
}
