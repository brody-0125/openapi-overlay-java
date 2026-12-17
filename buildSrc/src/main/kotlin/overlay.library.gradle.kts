plugins {
    id("overlay.java")
    `java-library`
    `maven-publish`
}

group = providers.gradleProperty("overlayGroup").get()
version = providers.gradleProperty("overlayVersion").get()
val bootVersion = providers.gradleProperty("bootVersion").get()

java.withSourcesJar()

// JitPack rewrites the sources variant to point to the binary. Let Gradle resolve
// the standard sources classifier from the POM for this repository only.
if (providers.gradleProperty("jitpack").isPresent) {
    tasks.withType<GenerateModuleMetadata>().configureEach { enabled = false }
}

// The test classpath includes optional integrations. Consumers select them through the starters.
configurations.testImplementation {
    extendsFrom(configurations.compileOnly.get())
}

dependencies {
    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:$bootVersion"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

tasks.withType<Jar>().configureEach {
    from(rootProject.file("LICENSE")) { into("META-INF") }
    manifest.attributes("Implementation-Title" to project.name, "Implementation-Version" to project.version)
}

val moduleName = project.name
val moduleDescription = provider { project.description }
val repositoryUrl = "https://github.com/brody-0125/openapi-overlay-java"
val verificationRepo = providers.gradleProperty("verificationRepo").orElse(".matrix-repository")
publishing {
    publications {
        create<MavenPublication>("library") {
            from(components["java"])
            pom {
                name.set(moduleName)
                description.set(moduleDescription)
                url.set("$repositoryUrl/tree/main/$moduleName")
                licenses {
                    license {
                        name.set("Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("brody-0125")
                        url.set("https://github.com/brody-0125")
                    }
                }
                scm { url.set(repositoryUrl) }
            }
        }
    }
    repositories {
        maven {
            name = "verification"
            url = rootProject.uri(verificationRepo.get())
        }
    }
}
