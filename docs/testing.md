# Verification

Use JDK 17 or later. The repository includes the Maven wrapper. Use `.\mvnw.cmd` on Windows.

## Libraries and sample apps

```sh
./mvnw clean verify
./mvnw -Ppetclinic,webflux clean verify
./mvnw clean install
./mvnw -f samples/pom.xml clean verify
```

In PowerShell, quote the combined profile argument as `"-Ppetclinic,webflux"`. The first command tests the seven library modules. The second also starts the PetClinic MVC and WebFlux HTTP tests. The final two commands install the libraries and exercise all four independent consumers. The samples use a separate parent and never install or deploy their own artifacts.

| Consumer | Checks |
| --- | --- |
| [PetClinic REST](../samples/petclinic/src/test/java/org/springframework/samples/petclinic/PetClinicOverlayTest.java) | Tomcat, H2, real owners and vets, Springdoc groups, action reports, JSON/YAML, Swagger UI configuration, Linkset GET, HEAD and conditional GET |
| [WebFlux](../samples/webflux/src/test/java/example/reactive/WebFluxOverlayTest.java) | Netty without MVC, OpenAPI 3.0, custom docs path, discovery headers and links |
| [Standalone](../samples/standalone/src/test/java/example/standalone/StarterConsumerTest.java) | Base starter without a web stack, Springdoc, the catalog library or Jackson 2 |
| [Catalog over HTTPS](../samples/catalog/src/test/java/example/catalog/CatalogHttpsTest.java) | Catalog starter without Springdoc or the Overlay engine, a custom catalog bean and a loopback TLS connection using a temporary certificate |

The HTTPS test requires the JDK's `keytool`. The client trusts its own temporary certificate and leaves the machine's trust store unchanged. PetClinic writes `original.json`, `catalog.json` and `linkset.json` to `samples/petclinic/target/comparison`.

## Compatibility matrix

PowerShell 7 runs the [matrix script](../scripts/verify-matrix.ps1). Each invocation builds the libraries once, then resolves them from an isolated local Maven repository. The script checks the actual Boot and Springdoc versions at runtime, fails on test errors or skips, and compares the SHA-256 hashes of the seven JARs inside PetClinic with the original build.

```powershell
./scripts/verify-matrix.ps1 -Suite Latest
./scripts/verify-matrix.ps1 -Suite Full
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

The lists are pinned so subsequent releases cannot change the scope of a run. Check `.matrix-results/compatibility.csv`, `sha256.txt` and the per-pair logs. Set `-Repository` and `-Report` to select different directories.

To run one pair after `./mvnw clean install`, use the independent samples build.

```sh
./mvnw -f samples/pom.xml -Dboot.version=4.1.3 -Dspringdoc.version=3.2.0 clean verify
```

## Overlay fixtures

The [compliance tests](../overlay-core/src/test/java/io/overlay12/ComplianceTest.java) run 753 JSONPath cases, 65 OAI development fixtures and eight earlier transformation sets. The suite also tests URI resolution, type errors, copy isolation, ordering, precision and concurrent reuse. See [third-party sources](../THIRD-PARTY.md) for pinned revisions and licenses.

Two adaptations matter when interpreting the results.

- The OAI pass fixture `actions-traits-example.yaml` uses `@.x-oai-traits`. The harness checks that RFC 9535 parsing rejects that spelling, then validates the same fixture with `@['x-oai-traits']`.
- The eight older sets retain their original files. The harness changes only the overlay version to `1.2.0` in memory and compares the resulting document with the supplied expected output.

These are project tests. The OpenAPI Initiative has not certified this implementation.

## Verify published artifacts

Local builds install under `io.github.brody-0125`. JitPack maps the installed modules to the public group `com.github.brody-0125.openapi-overlay-java`. The `jitpack` profile in the samples switches both the group and the repository.

[JitPack](https://docs.jitpack.io/building/#multi-module-projects) builds tagged revisions using [jitpack.yml](../jitpack.yml). Tags use the Maven version, for example `0.2.0`. Only the library modules participate in the default build. The release POMs carry explicit dependency versions, and the build attaches source JARs.

To test a published tag, check it out and use the [JitPack verification script](../scripts/verify-jitpack.ps1) with a new local Maven repository. The script builds only the consumers. It verifies the recorded repository for every POM and JAR, checks the module coordinates and compares the downloaded JARs with the copies inside PetClinic.

```powershell
./scripts/verify-jitpack.ps1 -Repository .matrix-repository/fresh-0.2.0
```

The script writes artifact URLs and SHA-256 values to `.matrix-results/jitpack/artifacts.csv`. To run just the consumers with Maven, use `./mvnw -f samples/pom.xml -Pjitpack -U clean verify` with a fresh local repository.
