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
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// Variables unificadas desde gradle.properties (single source of truth)
// Accesibles también en app/build.gradle.kts via providers.gradleProperty("appVersionCode"/"appVersionName")
val appVersionCode: String = providers.gradleProperty("appVersionCode").get()
val appVersionName: String = providers.gradleProperty("appVersionName").get()

rootProject.name = "dynamicwallpaper"
include(":app")
