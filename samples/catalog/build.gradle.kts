plugins {
    id("overlay.sample")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation(overlay("overlay-spring-boot-starter-api-catalog"))
}
