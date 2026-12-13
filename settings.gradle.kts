pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "LibreReader"

include(":core")
include(":data")
include(":ui")
include(":features:library")
include(":features:reader")
include(":features:collections")
include(":features:annotations")
include(":features:settings")
include(":app")