plugins {
    id("com.android.application")
}

android {
    namespace = "com.astra.launcher"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "com.astra.launcher"
        // Rhino 1.9.x uses MethodHandle APIs; Android O (API 26) is required.
        minSdk = 26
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
    implementation("org.mozilla:rhino:1.9.2")
    implementation("org.smali:dexlib2:2.5.2")
    implementation("androidx.core:core:1.15.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
    // Use the real JSON implementation in local JVM tests instead of Android's mocked stubs.
    testImplementation("org.json:json:20240303")
}
