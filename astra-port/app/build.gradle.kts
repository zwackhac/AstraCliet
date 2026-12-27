plugins {
    id("com.android.application")
}

android {
    namespace = "com.astra.launcher"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.astra.launcher"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-port"

        ndk {
            abiFilters += listOf("armeabi-v7a")
        }
    }

    externalNativeBuild {
        ndkBuild {
            path = file("../native/jni/Android.mk")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
}

dependencies {
    // Runtime only; legacy ModPE APIs are not exposed to scripts yet.
    implementation("org.mozilla:rhino:1.9.2")
}
