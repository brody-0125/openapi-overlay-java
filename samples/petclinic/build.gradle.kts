import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    id("overlay.sample")
    id("org.springframework.boot")
    alias(libs.plugins.openapi.generator) apply false
}

val springdocVersion = providers.gradleProperty("springdocVersion").get()
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-aspectj")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.data:spring-data-jdbc-core:1.2.1.RELEASE") {
        exclude(group = "org.springframework")
    }
    implementation(libs.mapstruct.api)
    annotationProcessor(libs.mapstruct.processor)
    implementation("jakarta.xml.bind:jakarta.xml.bind-api")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:$springdocVersion")
    implementation(overlay("overlay-spring-boot-starter-springdoc"))
    implementation(overlay("overlay-spring-boot-starter-api-catalog"))
    runtimeOnly("com.h2database:h2")
    testImplementation("tools.jackson.dataformat:jackson-dataformat-yaml")
}

// Only the Spring API interfaces and DTOs are part of this application's source set.
val generateApi = tasks.register<GenerateTask>("openApiGenerate") {
    inputSpec.set(layout.projectDirectory.file("src/main/resources/openapi.yml"))
    outputDir.set(layout.buildDirectory.dir("generated/openapi"))
    generatorName.set("spring")
    library.set("spring-boot")
    modelNameSuffix.set("Dto")
    apiPackage.set("org.springframework.samples.petclinic.rest.api")
    modelPackage.set("org.springframework.samples.petclinic.rest.dto")
    importMappings.put("Nullable", "org.jspecify.annotations.Nullable")
    globalProperties.putAll(mapOf("apis" to "", "models" to "", "supportingFiles" to "ApiUtil.java"))
    configOptions.putAll(mapOf(
        "generateJsonIncludeAnnotations" to "false",
        "generateJsonSetterNullsAnnotations" to "false",
        "interfaceOnly" to "true",
        "useTags" to "true",
        "performBeanValidation" to "true",
        "useSpringBoot4" to "true",
        "useJakartaEe" to "true",
        "openApiNullable" to "false",
        "hideGenerationTimestamp" to "true",
        "documentationProvider" to "springdoc",
    ))
}

sourceSets.main {
    java.srcDir(generateApi.flatMap { it.outputDir.dir("src/main/java") })
}

tasks.compileJava {
    options.compilerArgs.addAll(listOf(
        "-Amapstruct.defaultComponentModel=spring",
        "-Amapstruct.suppressGeneratorTimestamp=true",
    ))
}

tasks.bootJar {
    archiveFileName.set("petclinic-overlay.jar")
}

tasks.jar { enabled = false }

val snapshots = layout.buildDirectory.dir("comparison")
tasks.test {
    outputs.dir(snapshots)
    systemProperty("petclinic.snapshots", snapshots.get().asFile.absolutePath)
}

// Keep the binary checks independent of any project substitutions.
val useProjects = providers.gradleProperty("overlaySource").orElse("project").get() == "project"
val overlayGroup = providers.gradleProperty("overlayGroup").get()
val overlayVersion = providers.gradleProperty("overlayVersion").get()
val isOverlay = Spec<ComponentIdentifier> { component ->
    when (component) {
        is ProjectComponentIdentifier -> useProjects && component.projectName.startsWith("overlay-")
        is ModuleComponentIdentifier -> !useProjects && component.group == overlayGroup &&
            component.version == overlayVersion
        else -> false
    }
}
val runtime = configurations.runtimeClasspath.get().incoming
val overlayArtifacts = runtime.artifactView { componentFilter(isOverlay) }
val overlaySources = runtime.artifactView {
    componentFilter(isOverlay)
    withVariantReselection()
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.DOCUMENTATION))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        attribute(DocsType.DOCS_TYPE_ATTRIBUTE, objects.named(DocsType.SOURCES))
    }
}

val verifyOverlayJars = tasks.register<VerifyOverlayJars>("verifyOverlayJars") {
    group = "verification"
    description = "Check all seven packaged libraries and their Gradle source attachments."
    applicationJar.set(tasks.bootJar.flatMap { it.archiveFile })
    libraries.from(overlayArtifacts.files)
    sourceArchives.from(overlaySources.files)
    checksums.set(layout.buildDirectory.file("reports/overlay.sha256"))
}

tasks.check { dependsOn(verifyOverlayJars) }
