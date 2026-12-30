// لعبة وهمية صغيرة للاختبار على المحاكي فقط، ولا تُنشر مع التطبيق
plugins {
    id("com.android.application")
}

android {
    namespace = "com.lofi.testgame"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.lofi.testgame"
        minSdk = 26
        targetSdk = 33
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint {
        disable += "ExpiredTargetSdkVersion"
    }
}
