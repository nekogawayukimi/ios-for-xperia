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

rootProject.name = "libre-xperia"

include(":calculator")
include(":core:design")
include(":core:data")
include(":files")
include(":launcher")
include(":clock")
include(":phone")
include(":privacy")
include(":contacts")
include(":weather")
include(":messages")
include(":calendar")
