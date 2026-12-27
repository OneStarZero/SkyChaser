import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val vProps = Properties().apply {
    load(FileInputStream(rootProject.file("version.properties")))
}
val suffix = vProps.getProperty("VERSION_SUFFIX", "").trim()
val baseName = "${vProps["VERSION_MAJOR"]}.${vProps["VERSION_MINOR"]}.${vProps["VERSION_PATCH"]}"
val appVersionName = if (suffix.isEmpty()) baseName else "$baseName$suffix"
val appVersionCode = vProps["VERSION_CODE"].toString().toInt()

android {
    namespace = "com.sky.chaser"
    compileSdk = 34

    ndkVersion = "26.1.10909125"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    defaultConfig {
        applicationId = "com.sky.chaser"
        minSdk = 28
        targetSdk = 28
        versionCode = appVersionCode
        versionName = appVersionName

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("tflite", "param", "bin")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }

    signingConfigs {
        create("release") {
            val sf = project.findProperty("SKY_STORE_FILE") as String?
            if (sf != null) {
                storeFile = file(sf)
                storePassword = project.findProperty("SKY_STORE_PASSWORD") as String?
                keyAlias = project.findProperty("SKY_KEY_ALIAS") as String?
                keyPassword = project.findProperty("SKY_KEY_PASSWORD") as String?
            }
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += "ExpiredTargetSdkVersion"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (project.findProperty("SKY_STORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
}
