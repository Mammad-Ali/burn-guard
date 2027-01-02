pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "burn-guard"
include(":app")
include(":stage")
project(":stage").projectDir = file("tool/stage")
