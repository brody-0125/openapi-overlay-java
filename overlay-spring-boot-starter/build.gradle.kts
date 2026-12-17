plugins {
    id("overlay.library")
}

description = "Load and apply overlays in a Spring Boot application."

val bootVersion = providers.gradleProperty("bootVersion").get()
dependencies {
    api("org.springframework.boot:spring-boot-starter:$bootVersion")
    api(project(":overlay-core"))
    api(project(":overlay-spring-boot"))
}
