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
rootProject.name = "JiaRenXia"
include(":feature:guardian")
include(":app", ":core:model", ":core:kinship", ":core:designsystem", ":baselineprofile")
