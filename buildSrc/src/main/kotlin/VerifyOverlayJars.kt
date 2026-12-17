import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Check the libraries packaged by Spring Boot and the source archives Gradle resolves for them. */
@DisableCachingByDefault(because = "Comparing the local archives is inexpensive")
abstract class VerifyOverlayJars : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val applicationJar: RegularFileProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val libraries: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val sourceArchives: ConfigurableFileCollection

    @get:OutputFile
    abstract val checksums: RegularFileProperty

    @TaskAction
    fun verify() {
        val files = libraries.files.sortedBy { it.name }
        check(files.size == 7) { "Expected seven Overlay libraries, got ${files.map { it.name }}" }
        val sources = sourceArchives.files.sortedBy { it.name }
        val expected = files.map { "${it.nameWithoutExtension}-sources.jar" }.sorted()
        check(sources.map { it.name } == expected) {
            "Expected source archives $expected, Gradle resolved ${sources.map { it.name }}"
        }
        val digest = MessageDigest.getInstance("SHA-256")
        val hashes = ZipFile(applicationJar.get().asFile).use { archive ->
            files.map { file ->
                val entry = checkNotNull(archive.getEntry("BOOT-INF/lib/${file.name}")) {
                    "Missing ${file.name} in the application"
                }
                val hash = digest.digest(file.readBytes())
                val packaged = archive.getInputStream(entry).use { digest.digest(it.readBytes()) }
                check(hash.contentEquals(packaged)) { "Different bytes in the packaged ${file.name}" }
                "${HexFormat.of().formatHex(hash)}  ${file.name}"
            }
        }
        val sourceHashes = sources.map { file ->
            val hash = digest.digest(file.readBytes())
            "${HexFormat.of().formatHex(hash)}  ${file.name}"
        }
        checksums.get().asFile.writeText((hashes + sourceHashes).joinToString("\n", postfix = "\n"))
    }
}
