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
        // MuPDF (fitz) Android library
        maven { url = uri("https://maven.ghostscript.com/") }
    }
}
rootProject.name = "TrueScribe"
include(":app")
