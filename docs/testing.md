# Verification

Use JDK 17 or later. The Gradle Wrapper downloads Gradle 9.9.4 and checks the distribution against its SHA-256 digest. On Windows use `.\gradlew.bat` instead of `./gradlew`.

## GitHub Actions

[Gradle and Spring compatibility](../.github/workflows/ci.yml) runs a clean Gradle build on Temurin 17, 21 and 25. Each job publishes the seven libraries to its own verification repository. The samples then resolve those files as external dependencies. The version list lives in [verify-matrix.ps1](../scripts/verify-matrix.ps1).

| Event | JDK 17 | JDK 21 and 25, each |
| --- | --- | --- |
| Pull request | Latest (3 pairs) | Latest (3 pairs) |
| Push to `main` | Boundaries (12 pairs) | Boundaries (12 pairs) |
| Tag push | Full (62 pairs) | Boundaries (12 pairs) |

To run a different suite, open **Actions → Gradle and Spring compatibility → Run workflow**. The selected suite runs on all three JDKs. The job summary lists the runtime mapper, test count and verified archives for each pair. Download the CSV reports, Gradle logs and JUnit XML from the run's artifacts within 14 days.

A tag push also starts [Verify JitPack release](../.github/workflows/jitpack.yml) independently of the local build. Use a tag such as `0.2.2` that matches the intended dependency version. The workflow requests the core POM to start the JitPack build and retries while the tag propagates. It checks the public tag's commit, seven module names, POM coordinates and the SHA-256 values for 14 JARs from the build log. It then runs the Latest suite on JDK 17 against JitPack with Gradle caching disabled for the workflow.

To recheck a published tag, run **Verify JitPack release** from `main` and enter the tag. This uses the current verification scripts. For the same check locally, fetch the tag and run the following commands.

```powershell
git fetch origin tag 0.2.2
./scripts/verify-release.ps1 -Tag 0.2.2
```

## Build and test

Run commands from the repository root.

| Command | What it runs |
| --- | --- |
| `./gradlew clean build` | Seven libraries, all four samples and the PetClinic packaging check |
| `./gradlew -PlibrariesOnly clean build` | The libraries and their tests |
| `./gradlew :overlay-core:test` | The Overlay engine tests and upstream fixtures |
| `./gradlew :samples:check` | All consumer tests and the packaged JAR comparison |
| `./gradlew :samples:petclinic:bootRun` | PetClinic on the loopback interface |
| `./gradlew :samples:petclinic:bootJar` | The executable `samples/petclinic/build/libs/petclinic-overlay.jar` |

The default sample build uses project dependencies. The OpenAPI Generator task creates the Java interfaces and DTOs under `samples/petclinic/build/generated/openapi`. MapStruct runs during Java compilation.

| Consumer | Checks |
| --- | --- |
| [PetClinic REST](../samples/petclinic/src/test/java/org/springframework/samples/petclinic/PetClinicOverlayTest.java) | Tomcat, H2, real owners and vets, Springdoc groups, action reports, JSON/YAML, Swagger UI configuration, Linkset GET, HEAD and conditional GET |
| [WebFlux](../samples/webflux/src/test/java/example/reactive/WebFluxOverlayTest.java) | Netty without MVC, OpenAPI 3.0, custom docs path, discovery headers and links |
| [Standalone](../samples/standalone/src/test/java/example/standalone/StarterConsumerTest.java) | Base starter without a web stack, Springdoc, the catalog library or Jackson 2 |
| [Catalog over HTTPS](../samples/catalog/src/test/java/example/catalog/CatalogHttpsTest.java) | Catalog starter without Springdoc or the Overlay engine, a custom catalog bean and a loopback TLS connection using a temporary certificate |

The HTTPS test requires the JDK's `keytool`. The client trusts its own temporary certificate and leaves the machine's trust store unchanged. PetClinic writes `original.json`, `catalog.json` and `linkset.json` to `samples/petclinic/build/comparison`.

## Test the published form locally

Publish to an isolated repository in `.matrix-repository` and resolve the seven modules from that directory. These commands leave the user's Maven cache untouched.

```sh
./gradlew -PlibrariesOnly clean build publishAllPublicationsToVerificationRepository
./gradlew -PoverlaySource=local :samples:check
./gradlew -PoverlaySource=local "-PbootVersion=4.1.3" "-PspringdocVersion=3.2.0" :samples:check
```

To use a different directory, add `-PverificationRepo=/absolute/path` to the publication and sample commands. Keep the quotes around version arguments in PowerShell. The app applies its own Boot BOM. The [packaging check](../buildSrc/src/main/kotlin/VerifyOverlayJars.kt) verifies all seven library JARs in `BOOT-INF/lib` against the resolved dependencies. It also requests the source archives for the same modules through a [Gradle artifact view](https://docs.gradle.org/current/userguide/artifact_views.html). It writes the 14 SHA-256 hashes to `samples/petclinic/build/reports/overlay.sha256`. In binary mode the check accepts only modules with the selected group and version.

## Compatibility matrix

The [matrix script](../scripts/verify-matrix.ps1) requires PowerShell 7. The local run builds and publishes once. For each pair it reruns the sample tests, reads Gradle's JUnit XML reports, rejects errors and skips, and checks the runtime versions and packaged JARs.

```powershell
./scripts/verify-matrix.ps1 -Suite Latest
./scripts/verify-matrix.ps1 -Suite Full
./scripts/verify-matrix.ps1 -Source JitPack -Suite Full
```

| Suite | Coverage |
| --- | --- |
| `Latest` | One recent pair per Boot line |
| `Boundaries` | The earliest pair and each listed Springdoc patch on the last Boot patch in each line |
| `Patches` | Boundaries plus every listed Boot patch with the latest listed Springdoc patch in its line |
| `Full` | Every combination within each row below |

| Spring Boot patches | Springdoc patches | Pairs |
| --- | --- | ---: |
| 4.0.0 through 4.0.10 | 3.0.0 through 3.0.3 | 44 |
| 4.1.0 through 4.1.3 | 3.1.0, 3.1.1, 3.2.0, 3.2.1 | 16 |
| 4.2.0 | 3.2.1, 3.3.0 | 2 |

See `.matrix-results/compatibility.csv`, `artifacts.csv` and the per-pair Gradle logs. Use `-Report` for a different report directory or `-GradleUserHome` for an isolated Gradle cache. The local run also accepts `-Repository` for its publication directory.

## Overlay fixtures

The [compliance tests](../overlay-core/src/test/java/io/overlay12/ComplianceTest.java) run 753 JSONPath cases, 65 OAI development fixtures and eight earlier transformation sets. The suite also tests URI resolution, type errors, copy isolation, ordering, precision and concurrent reuse. See [third-party sources](../THIRD-PARTY.md) for pinned revisions and licenses.

Two adaptations matter when interpreting the results.

- The OAI pass fixture `actions-traits-example.yaml` uses `@.x-oai-traits`. The harness checks that RFC 9535 parsing rejects that spelling, then validates the same fixture with `@['x-oai-traits']`.
- The eight older sets retain their original files. The harness changes only the overlay version to `1.2.0` in memory and compares the resulting document with the supplied expected output.

These are project tests. The OpenAPI Initiative has not certified this implementation.

## Verify JitPack

[JitPack](https://docs.jitpack.io/building/#multi-module-projects) runs the [Gradle build](../jitpack.yml) with `-PlibrariesOnly -Pjitpack` and `publishToMavenLocal`. The release tag matches `overlayVersion` in [gradle.properties](../gradle.properties). The public coordinates are `com.github.brody-0125.openapi-overlay-java:<module>:0.2.2`. Only library modules apply the publication plugin.

On JitPack, `-Pjitpack` [disables Gradle Module Metadata](https://docs.gradle.org/current/userguide/publishing_gradle_module_metadata.html). JitPack rewrote the `sources` URLs in the 0.2.1 metadata to point to binary JARs. With the POM and `-sources.jar` files, Gradle resolves both correctly. Local publications still include Gradle Module Metadata.

Use a published tag's checkout and run the samples against JitPack.

```sh
./gradlew -PoverlaySource=jitpack :samples:check
```

For an independent download check, the [JitPack script](../scripts/verify-jitpack.ps1) downloads each binary JAR, source JAR and POM, checks the coordinates and compares the hashes of all 14 JARs with the packaged libraries and the source archives Gradle selected. The script writes `artifacts.csv` and `compatibility.csv` to `.matrix-results/jitpack`. For a cold download, pass a new directory as `-GradleUserHome`.

```powershell
./scripts/verify-jitpack.ps1 -GradleUserHome .matrix-repository/fresh-0.2.2
./scripts/verify-jitpack.ps1 -Boot 4.0.10 -Springdoc 3.0.3
```
