plugins {
    id("overlay.java")
}

val bootVersion = providers.gradleProperty("bootVersion").get()
val springdocVersion = providers.gradleProperty("springdocVersion").get()

dependencies {
    implementation(enforcedPlatform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

tasks.test {
    systemProperty("expected.boot", bootVersion)
    systemProperty("expected.springdoc", springdocVersion)
}
