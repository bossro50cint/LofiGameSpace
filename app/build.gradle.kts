// في AGP 9 دعم Kotlin مدمج، لذلك لا نضيف إضافة kotlin-android
plugins {
    id("com.android.application")
}

android {
    namespace = "com.lofi.gamespace"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lofi.gamespace"
        minSdk = 26      // أندرويد 8 فما فوق
        targetSdk = 33   // أندرويد 13 (هاتفك)
        versionCode = 1
        versionName = "0.1-stage1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        // التطبيق للتثبيت المباشر وليس لمتجر Play
        disable += "ExpiredTargetSdkVersion"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
