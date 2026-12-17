pluginManagement {
    val bootVersion = providers.gradleProperty("bootVersion").get()
    plugins {
        id("org.springframework.boot") version bootVersion
    }
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "openapi-overlay-java"

val overlaySource = providers.gradleProperty("overlaySource").orElse("project").get()
require(overlaySource in setOf("project", "local", "jitpack")) {
    "Use -PoverlaySource=project, local or jitpack"
}
val overlayGroup = providers.gradleProperty("overlayGroup").get()
val verificationRepo = providers.gradleProperty("verificationRepo").orElse(".matrix-repository").get()

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        if (overlaySource != "project") {
            exclusiveContent {
                forRepository {
                    maven {
                        name = overlaySource
                        url = if (overlaySource == "jitpack") uri("https://jitpack.io") else uri(verificationRepo)
                    }
                }
                filter { includeGroup(overlayGroup) }
            }
        }
    }
}

include(
    "overlay-core",
    "overlay-api-catalog",
    "overlay-spring-boot",
    "overlay-spring-boot-starter",
    "overlay-springdoc",
    "overlay-spring-boot-starter-springdoc",
    "overlay-spring-boot-starter-api-catalog",
)
if (!providers.gradleProperty("librariesOnly").isPresent) {
    include("samples:petclinic", "samples:webflux", "samples:standalone", "samples:catalog")
}
