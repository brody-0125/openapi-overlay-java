plugins {
    id("overlay.library")
}

description = "Publish an RFC 9727 catalog with Spring MVC or WebFlux."

val bootVersion = providers.gradleProperty("bootVersion").get()
dependencies {
    api("org.springframework.boot:spring-boot-starter:$bootVersion")
    api(project(":overlay-api-catalog"))
    api(project(":overlay-spring-boot"))
}
