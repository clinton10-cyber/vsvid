plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "tech.clinton.vsvid"
    compileSdk = 34

    defaultConfig {
        applicationId = "tech.clinton.vsvid"
        minSdk = 26
        targetSdk = 34
        versionCode = runNumber
        versionName = "1.0.$runNumber"
    }

    // One fixed key (app/vsvid.keystore) signs every build, so each new APK installs over the old one.
    // GitHub secrets KEYSTORE_* override it if you ever set them.
    val ksPath = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        create("clin") {
            if (ksPath != null && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            } else {
                storeFile = file("vsvid.keystore")
                storePassword = "vsvid123"
                keyAlias = "vsvid"
                keyPassword = "vsvid123"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("clin")
        }
        debug {
            signingConfig = signingConfigs.getByName("clin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    val media3 = "1.3.1"
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-common:$media3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")
}
