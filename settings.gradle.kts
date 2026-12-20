pluginManagement {
    repositories {
        google()
        if (providers.environmentVariable("LUNA_MAVEN_MIRROR").orNull == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        } else {
            mavenCentral()
        }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        providers.environmentVariable("LUNA_ROBOLECTRIC_DIR").orNull?.let { root ->
            exclusiveContent {
                forRepository { maven(file("$root/maven")) }
                filter { includeModule("org.robolectric", "nativeruntime-dist-compat") }
            }
        }
        // Gradle queries every configured repository for version ranges.
        // Use one Central endpoint per attempt so a 429 cannot veto the mirror.
        if (providers.environmentVariable("LUNA_MAVEN_MIRROR").orNull == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        } else {
            mavenCentral()
        }
    }
}
rootProject.name = "LunaVista"
include(":app")
