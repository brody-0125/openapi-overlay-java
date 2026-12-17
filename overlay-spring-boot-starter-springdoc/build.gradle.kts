plugins {
    id("overlay.library")
}

description = "Add overlays to an existing Springdoc MVC or WebFlux application."

dependencies {
    api(project(":overlay-spring-boot-starter"))
    api(project(":overlay-springdoc"))
}
