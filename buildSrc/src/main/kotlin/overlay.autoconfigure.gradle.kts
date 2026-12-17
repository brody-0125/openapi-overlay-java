plugins {
    id("overlay.library")
}

val bootVersion = providers.gradleProperty("bootVersion").get()
dependencies {
    api("org.springframework.boot:spring-boot-autoconfigure:$bootVersion")
    compileOnly(platform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    annotationProcessor("org.springframework.boot:spring-boot-autoconfigure-processor:$bootVersion")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor:$bootVersion")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
