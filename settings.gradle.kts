pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                maven("https://jitpack.io")
            }
            filter {
                includeModule("com.github.termux.termux-app", "terminal-emulator")
                includeModule("com.github.termux.termux-app", "terminal-view")
            }
        }
    }
}

rootProject.name = "NEXCODE"
include(":app")
include(":core:model")
include(":core:common")
include(":core:storage")
include(":core:ui")
include(":feature:workspace")
include(":feature:editor")
include(":feature:terminal")
include(":feature:extensions")
include(":feature:settings")
