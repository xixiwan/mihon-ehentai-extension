plugins {
    id("com.android.application")
    // AGP 9 includes Kotlin; do not apply the old kotlin-android plugin.
}

android {
    namespace = "eu.kanade.tachiyomi.extension.all.pixivplus.v14"
    compileSdk = 36

    defaultConfig {
        applicationId = "eu.kanade.tachiyomi.extension.all.pixivplus.v14"
        minSdk = 21
        targetSdk = 36
        versionCode = 7
        // Leading 1.4: legacy extension loaders read the API level from it.
        versionName = "1.4.5"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The site logic is shared with :pixiv; only the 1.6 wrapper source is excluded.
    sourceSets["main"].kotlin.srcDir("../pixiv/src/main/kotlin")
    sourceSets["main"].kotlin.exclude("**/pixivplus/PixivPlus.kt")
    sourceSets["main"].res.srcDir("../pixiv/src/main/res")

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
            output.outputFileName.set("tachiyomi-all.pixiv-plus-v1.4.5.apk")
        }
    }
}

dependencies {
    // extensions-lib 1.4 (classic RxJava Observable API), as used by Tachimanga
    // and older Tachiyomi forks. compileOnly: the host app supplies these classes.
    compileOnly("com.github.tachiyomiorg:extensions-lib:1.4.4") {
        exclude(group = "com.github.inorichi.injekt", module = "injekt-core")
    }
    compileOnly("io.reactivex:rxjava:1.3.8")
    compileOnly("org.jsoup:jsoup:1.22.2")
    compileOnly("com.squareup.okhttp3:okhttp:5.4.0")
    compileOnly("com.github.null2264.injekt:injekt-core:4135455a2a")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
}






