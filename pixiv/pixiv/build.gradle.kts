plugins {
    id("com.android.application")
    // AGP 9 includes Kotlin; do not apply the old kotlin-android plugin.
}

android {
    namespace = "eu.kanade.tachiyomi.extension.all.pixivplus"
    compileSdk = 36

    defaultConfig {
        applicationId = "eu.kanade.tachiyomi.extension.all.pixivplus"
        minSdk = 21
        targetSdk = 36
        versionCode = 8
        // The leading 1.6 is what legacy extension loaders use to recognise the
        // extensions-lib API level. This build targets Mihon 0.20+ / 0.21+.
        versionName = "1.6.6"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        getByName("debug") {
            val localKey = rootProject.file("keystore/debug.keystore")
            val sharedKey = rootProject.file("../keystore/debug.keystore")
            val signingFile = when {
                localKey.exists() -> localKey
                sharedKey.exists() -> sharedKey
                else -> null
            }
            if (signingFile != null) {
                storeFile = signingFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        checkReleaseBuilds = false
    }

    packaging {
        resources.excludes += "kotlin-tooling-metadata.json"
    }

    dependenciesInfo {
        includeInApk = false
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("tachiyomi-all.pixiv-plus-v1.6.6.apk")
        }
    }
}

dependencies {
    // Provided by Mihon at runtime. compileOnly keeps the APK tiny.
    compileOnly("com.github.keiyoushi:extensions-lib:6e0c96cea8")
    compileOnly("org.jsoup:jsoup:1.22.2")
    compileOnly("com.squareup.okhttp3:okhttp:5.4.0")
    compileOnly("com.github.null2264.injekt:injekt-core:4135455a2a")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    testImplementation("com.github.keiyoushi:extensions-lib:6e0c96cea8")
    testImplementation("org.jsoup:jsoup:1.22.2")
    testImplementation("com.squareup.okhttp3:okhttp:5.4.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    testImplementation("junit:junit:4.13.2")
}







