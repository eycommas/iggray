plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.igtimer.gray"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.igtimer.gray"
        minSdk = 29
        targetSdk = 34
        // Her GitHub derlemesinde versionCode otomatik artar
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0)
        versionName = "2.2"
    }

    // Sabit imza: her derleme ayni anahtarla imzalanir, boylece guncellemeler ustune kurulur
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildFeatures {
        aidl = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
