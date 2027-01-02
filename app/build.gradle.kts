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
        targetSdk = 33   // أندرويد 13
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "2.0.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // مفتاح توقيع ثابت (ينشئه GitHub) حتى تُثبَّت التحديثات فوق النسخة القديمة
    signingConfigs {
        getByName("debug") {
            val key = rootProject.file("signing/app.keystore")
            if (key.exists()) storeFile = key
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        aidl = true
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

    // صلاحيات ADB بدون روت ولا كمبيوتر
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
