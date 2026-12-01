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

rootProject.name = "MindroidAI"

// Modules are added phase by phase, only once they contain real code.
include(":app")
include(":core")
include(":design-system")
include(":local-storage")
include(":llm-engine")
include(":agent-engine")
include(":accessibility-engine")
include(":model-manager")
include(":voice-engine")
