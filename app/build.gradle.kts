plugins {
    id("com.android.application")
}

android {
    namespace = "com.tieba.multi.client"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tieba.multi.client"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    signingConfigs {
        create("release") {
            storeFile = file("../tieba.jks")
            storePassword = "tieba2026"
            keyAlias = "tieba"
            keyPassword = "tieba2026"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
