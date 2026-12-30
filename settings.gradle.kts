// Tells Gradle (the build tool) where to find plugins and libraries.
pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Turnus"
include(":app")
