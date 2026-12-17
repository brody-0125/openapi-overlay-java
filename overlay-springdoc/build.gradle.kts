plugins {
    id("overlay.autoconfigure")
}

description = "Apply overlays to selected Springdoc groups."

val springdocVersion = providers.gradleProperty("springdocVersion").get()
dependencies {
    compileOnly(project(":overlay-spring-boot"))
    compileOnly(project(":overlay-core"))
    compileOnly("org.springdoc:springdoc-openapi-starter-common:$springdocVersion")
    compileOnly(libs.jackson.databind)
    // Springdoc 3.0 through 3.2.0 provide Jackson 2 at runtime.
    compileOnly("com.fasterxml.jackson.core:jackson-databind")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springdoc:springdoc-openapi-starter-webmvc-api:$springdocVersion")
}
