pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "schlegel-sso"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":bootstrap", ":api", ":app", ":infrastructure", ":domain")
