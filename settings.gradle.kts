rootProject.name = "Rx"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":app:client")
include(":app:pharm")
include(":app:admin")
include(":desktopApp")
include(":shared")
include(":core:design")
include(":core:model")
include(":core:common")
include(":core:data")
include(":feat:client")
include(":feat:pharm")
include(":feat:admin")
include(":probe:api24")


