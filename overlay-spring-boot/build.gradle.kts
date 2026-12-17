plugins {
    id("overlay.autoconfigure")
}

description = "Spring Boot auto-configuration for overlays and API discovery."

dependencies {
    compileOnly(project(":overlay-core"))
    compileOnly(project(":overlay-api-catalog"))
    compileOnly("org.springframework:spring-web")
    testImplementation(libs.jackson.databind)
}
