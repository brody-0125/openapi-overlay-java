plugins {
    id("overlay.sample")
}

val springdocVersion = providers.gradleProperty("springdocVersion").get()
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springdoc:springdoc-openapi-starter-webflux-api:$springdocVersion")
    implementation(overlay("overlay-spring-boot-starter-springdoc"))
    implementation(overlay("overlay-spring-boot-starter-api-catalog"))
}
