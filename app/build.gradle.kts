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

    buildFeatures {
        buildConfig = true
    }

    // 允许 aapt 压缩模型资源以减小 APK
    // TFLiteDetector 和 NcnnDetector 都通过流读取 assets，压缩后仍可正常加载
    androidResources {
        noCompress.clear()
    }

    packaging {
        jniLibs {
            // 压缩 .so，进一步减小 APK 体积
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.kotlin_module",
                "META-INF/*.kotlin_metadata",
                "META-INF/*.kotlin_builtins",
                "META-INF/*.version"
            )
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
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = true
            isDebuggable = false
            isJniDebuggable = false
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
        freeCompilerArgs += listOf(
            "-Xno-param-assertions",
            "-Xno-call-assertions",
            "-Xno-receiver-assertions"
        )
    }
}

dependencies {
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
}
