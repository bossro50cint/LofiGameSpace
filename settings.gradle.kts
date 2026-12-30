pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "LofiGameSpace"
include(":app")
// للاختبار على المحاكي فقط
include(":testgame")
project(":testgame").projectDir = file("tools/testgame")
