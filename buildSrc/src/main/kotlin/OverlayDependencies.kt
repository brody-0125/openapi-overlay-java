import org.gradle.api.Project
import org.gradle.api.artifacts.Dependency

/** Choose a project or a published module without silently substituting local classes. */
fun Project.overlay(module: String): Dependency {
    val source = providers.gradleProperty("overlaySource").orElse("project").get()
    if (source == "project") return dependencies.project(mapOf("path" to ":$module"))

    val group = providers.gradleProperty("overlayGroup").get()
    val version = providers.gradleProperty("overlayVersion").get()
    return dependencies.create("$group:$module:$version")
}
