pluginManagement {
    repositories {
        google { content { includeGroupByRegex("com[.]android.*|androidx.*|com[.]google[.]testing.*") } }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google { content { includeGroupByRegex("com[.]android.*|androidx.*|com[.]google[.]android.*|com[.]google[.]testing.*") } }
        mavenCentral()
    }
}
rootProject.name = "tide-android"
include(":app")
