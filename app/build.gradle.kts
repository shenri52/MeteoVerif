plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.meteocomparateur"
    compileSdk = 35

    // CI injects signing material through environment variables. Local builds may
    // continue using the developer's standard Android debug keystore.
    val signingStoreFilePath = System.getenv("ANDROID_KEYSTORE_PATH")
        ?: "${System.getProperty("user.home")}/.android/debug.keystore"
    val signingStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: "android"
    val signingKeyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: "androiddebugkey"
    val signingKeyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: "android"

    signingConfigs {
        create("ci") {
            storeFile = file(signingStoreFilePath)
            storePassword = signingStorePassword
            keyAlias = signingKeyAlias
            keyPassword = signingKeyPassword
        }
    }

    defaultConfig {
        applicationId = "fr.meteocomparateur"
        minSdk = 26
        targetSdk = 35
        versionCode = 46
        versionName = "0.18.7"
    }

    buildTypes {
        debug {
            // Keep the standard Android debug key; never sign debug APKs with the publication key.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = false
            // Personal distribution: trusted CI builds use the dedicated release certificate.
            // Pull requests use a disposable key and cannot update installed builds.
            signingConfig = signingConfigs.getByName("ci")
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core:1.15.0")
    testImplementation("junit:junit:4.13.2")
}
