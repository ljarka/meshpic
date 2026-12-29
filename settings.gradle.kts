pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "meshpic"
include(":app")
include(":core:model")
include(":core:codec")
include(":core:database")
include(":core:radio")
include(":core:ui")
include(":core:testing")
include(":feature:radio")
include(":feature:chat")
include(":feature:conversations")
include(":feature:people")
include(":feature:channels")
include(":feature:picture")
