# 설계 검토 · Overlay 0.2.2

## 결정

**Spring Boot 4.0, 4.1, 4.2에서 동일한 라이브러리 바이너리를 사용한다.** Boot와 Springdoc의 버전 조합은 사용하는 앱에서 관리한다. 이 프로젝트는 [Spring Boot 커스텀 스타터 제작 지침](https://docs.spring.io/spring-boot/reference/features/developing-auto-configuration.html)을 따른 제3자 라이브러리다.

[Springdoc 호환표](https://springdoc.org/#what-is-the-compatibility-matrix-of-springdoc-openapi-with-spring-boot)를 기준으로 4.0.x에는 3.0.x, 4.1.x에는 3.1.x∼3.2.x, 4.2.x에는 3.2.1∼3.3.x를 사용한다. 최신 패치를 사용하는 예시는 [빠른 시작](../README.md)에 정리했다.

| 검토안 | 결과와 판단 근거 |
| --- | --- |
| Boot 4.0, 4.1, 4.2별 별도 JAR | 보류. 한 Boot 계열 안에서도 Springdoc 매퍼의 반환 타입이 달라진다. 세 세트의 호환성 코드를 관리할 근거가 부족하다. |
| Springdoc과 Swagger UI를 스타터에 고정 | 보류. MVC와 WebFlux, UI 포함 여부를 사용하는 앱에서 결정할 수 있어야 한다. |
| 독립된 두 Java 모듈, 선택적 자동 설정, 용도별 스타터 세 개 | 채택. Overlay 처리, Springdoc 연동, RFC 9727 게시를 개별적으로 선택하고 앱의 Boot BOM으로 버전을 관리한다. |

## 모듈 경계

```mermaid
flowchart TD
    App["응용 프로그램"] --> Bridge["overlay-spring-boot-starter-springdoc"]
    App --> SD["앱이 선택한 Springdoc MVC 또는 WebFlux"]
    Bridge --> Adapter["overlay-springdoc"]
    Bridge --> Basic["overlay-spring-boot-starter"]
    Basic --> Boot["overlay-spring-boot"]
    Basic --> Core["overlay-core"]
    Basic --> SB["spring-boot-starter"]
    Adapter -. "optional" .-> SD
    Adapter -. "optional" .-> Boot
    Boot -. "optional" .-> Core
    Discovery["overlay-spring-boot-starter-api-catalog"] --> Publisher["overlay-api-catalog"]
    Discovery --> Boot
    Discovery --> SB
    Boot -. "optional" .-> Publisher
```

| 모듈 | 책임 | 수정할 상황 |
| --- | --- | --- |
| [overlay-core](../overlay-core) | 문서 파싱, URI, JSONPath, 재사용 액션과 변환 결과. Spring 의존성 없음 | Overlay 명세가 바뀌거나 엔진 동작을 고칠 때 |
| [overlay-api-catalog](../overlay-api-catalog) | API 주소와 문서 링크를 RFC 9264 JSON Linkset으로 구성 | 카탈로그 데이터 형식이나 직렬화를 바꿀 때 |
| [overlay-spring-boot](../overlay-spring-boot) | 리소스 로딩, 시작 시 컴파일, 엄격 모드, 카탈로그 HTTP 요청 처리 | Spring 설정, 리소스 로딩 및 게시 정책을 바꿀 때 |
| [overlay-spring-boot-starter](../overlay-spring-boot-starter/build.gradle.kts) | Boot 기본 스타터, 자동 설정과 코어를 조합 | 기본 의존성 구성을 바꿀 때 |
| [overlay-springdoc](../overlay-springdoc) | Springdoc 모델 변환, 그룹 등록과 매퍼 호환성 | Springdoc 연동 API가 바뀔 때 |
| [overlay-spring-boot-starter-springdoc](../overlay-spring-boot-starter-springdoc/build.gradle.kts) | Boot용 스타터와 Springdoc 어댑터를 조합 | 통합 스타터의 의존성 구성을 바꿀 때 |
| [overlay-spring-boot-starter-api-catalog](../overlay-spring-boot-starter-api-catalog/build.gradle.kts) | Boot 기본 스타터, 자동 설정과 RFC 9727 모듈을 조합 | API 검색 기능에 필요한 의존성을 바꿀 때 |

스타터 세 개는 실행 코드가 없는 의존성 JAR이다. 자동 설정 JAR에 `AutoConfiguration.imports`, `spring-autoconfigure-metadata.properties`, `spring-configuration-metadata.json`이 들어간다. 컴포넌트 스캔이나 별도 `@Enable...` 선언은 필요 없다. Boot의 설정 및 자동 설정 annotation processor를 모두 사용한다.

## RFC 9727과 업무 분류의 관계

클라이언트는 [RFC 9727](https://www.rfc-editor.org/rfc/rfc9727.html)에 따라 `/.well-known/api-catalog`를 조회한다. HEAD는 `Link` 헤더에 카탈로그 주소를 제공한다. GET은 JSON Linkset으로 실제 API 주소와 관련 문서 링크를 반환한다. PetClinic에서는 `item`에 있는 `/api/owners` 주소를 `anchor`에서 찾고 `service-desc`를 따라 `/v3/api-docs/catalog`로 이동하면 `listOwners`의 `x-catalog`에서 업무 기능을 읽을 수 있다. `x-catalog` 필드 이름과 내용은 예제에서 정한 규칙이다.

`openapi.catalog.enabled`는 독립적인 게시 설정이다. `ApiCatalogAutoConfiguration`은 설정이나 사용자 `ApiCatalog` 빈에서 공개할 목록을 정한다. 등록된 모든 컨트롤러를 자동 공개하지 않는다. 외부 주소는 `openapi.catalog.origin`에서 가져온다. 프록시 뒤에서 서비스한다면 공개 주소의 루트에 표준 경로를 연결해야 한다. [설정 및 배포 예시](api-catalog.md)를 참고한다.

### 의존성 소유권

- 애플리케이션은 기존 Boot BOM을 유지한다. Springdoc 사용 시 기존의 MVC 또는 WebFlux용 API/UI 스타터 중 하나를 호환 버전으로 명시한다. Overlay 스타터가 웹 서버나 UI를 추가하지 않는다.
- 두 자동 설정 모듈의 대상 기술 의존성은 `compileOnly`로 선언한다. 엔진과 통합 코드를 직접 조합할 때만 자동 설정 모듈을 단독 참조한다.
- `overlay-core`의 JSON 및 YAML 처리는 Jackson 3을 사용한다. Springdoc의 Jackson 2 연동은 어댑터 내부에서만 필요하다. 이를 최신 Springdoc 앱으로 전이하지 않는다.
- [샘플 공통 설정](../buildSrc/src/main/kotlin/overlay.sample.gradle.kts)에서 각 앱이 선택한 Spring Boot BOM을 `enforcedPlatform`으로 적용한다. 전이 의존성이 더 높은 버전을 요구해도 검증 대상 버전으로 실행한다.
- [라이브러리 공통 설정](../buildSrc/src/main/kotlin/overlay.library.gradle.kts)에서 7개 모듈만 배포한다. 각 모듈에 독립적인 POM과 Gradle Module Metadata를 생성한다. JitPack은 소스 JAR의 경로를 바이너리 경로로 덮어쓰기 때문에 JitPack 배포에서만 `.module` 생성을 끈다. Gradle은 이 경우 POM과 `sources` 분류자를 사용한다.
- 기본 빌드는 프로젝트 의존성을 사용한다. `-PoverlaySource=local` 또는 `-PoverlaySource=jitpack`을 지정하면 [선택한 저장소](../settings.gradle.kts)의 라이브러리를 사용한다. [검증 작업](../buildSrc/src/main/kotlin/VerifyOverlayJars.kt)은 Gradle이 선택한 JAR 7개와 PetClinic 실행 파일에 포함된 JAR을 SHA-256으로 대조한다. 소스 JAR 7개도 Gradle로 받아 검증한다.

## 일어나는 순서와 실패 지점

1. `OverlayAutoConfiguration`이 엔진과 설정을 확인한다. `openapi.overlay.enabled=false`면 기본 빈을 만들지 않는다.
2. `OverlaySourceLoader`가 위치마다 UTF-8 문서와 절대 URI를 제공한다. `SpringResourceOverlayLoader`는 classpath와 file 리소스를 지원한다. classpath는 IDE와 실행 JAR에서 동일한 논리 URI를 유지한다.
3. `OverlayPipeline`이 리소스별로 `OverlayProcessor.compile`을 호출한다. 잘못된 버전, 참조, 쿼리, 누락 파일 등은 시작 시 위치와 함께 실패한다. 컴파일된 계획을 재사용하며 적용마다 독립된 입력 트리를 생성한다.
4. `OverlaySpringdocConfiguration`은 웹 애플리케이션에서 Springdoc과 변환기가 존재하고 API 문서가 켜져 있을 때 동작한다. 그룹 판정에 앞서 빈 정의를 등록하므로 Springdoc이 그룹별 캐시를 구성할 수 있다.
5. `SpringdocOverlay`는 커스터마이저를 만들어 지정한 그룹에만 연결한다. 자동 그룹은 명시적으로 켠 경우에만 등록한다. 기본 파이프라인에 리소스가 없는데 그룹을 켜면 시작 단계에서 안내한다.
6. 실제 문서가 생성될 때 Springdoc의 매퍼로 모델을 직렬화하고 설정 순서대로 Overlay를 적용한다. 처리된 모델을 읽은 후에만 기존 그룹 모델에 반영한다. 매칭 수와 타입 호환성, `extends` 일치 여부는 이 시점에 확인할 수 있다. 첫 요청에서 발생할 오류까지 배포 전에 잡으려면 문서 엔드포인트를 통합 테스트에서 호출한다.
7. 원본 및 다른 그룹에는 전역 `OpenApiCustomizer`를 주입하지 않는다. Springdoc의 그룹별 캐시와 사용자 설정을 그대로 따른다. 파일 변경은 기본적으로 재시작 시 반영한다.

## 왜 Springdoc 매퍼를 직접 호출하지 않는가

[3.2.0 매퍼](https://github.com/springdoc/springdoc-openapi/blob/v3.2.0/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/providers/ObjectMapperProvider.java)의 `jsonMapper()` 반환 타입은 `com.fasterxml.jackson.databind.ObjectMapper`이고 [3.2.1 매퍼](https://github.com/springdoc/springdoc-openapi/blob/v3.2.1/springdoc-openapi-starter-common/src/main/java/org/springdoc/core/providers/ObjectMapperProvider.java)부터는 `tools.jackson.databind.ObjectMapper`다. JVM 메서드 식별자에 반환 타입이 포함되므로 한쪽을 기준으로 직접 컴파일한 호출은 다른 쪽에서 `NoSuchMethodError`를 일으킬 수 있다. Boot 4.1.3에서 두 조합을 모두 실행해 차이를 확인했다.

[SpringdocJson](../overlay-springdoc/src/main/java/io/overlay12/springdoc/SpringdocJson.java)이 인자 없는 공개 메서드 한 개만 리플렉션으로 찾고 반환된 실제 인스턴스에 맞춰 타입이 지정된 코드를 호출한다. 클래스패스에 두 Jackson이 모두 있는 경우에도 Springdoc의 모듈과 mixin을 그대로 사용한다. Jackson 2 코드는 별도 내부 클래스에 격리했다. 메서드에 대한 RuntimeHints도 등록했다. 네이티브 이미지 빌드는 검증 범위 밖이다.

## 변경과 회귀 테스트

| 변경할 부분 | 확인할 테스트 |
| --- | --- |
| 코어 동작과 스레드 간 격리 | [ComplianceTest](../overlay-core/src/test/java/io/overlay12/ComplianceTest.java), [CompiledOverlayTest](../overlay-core/src/test/java/io/overlay12/CompiledOverlayTest.java) |
| 저장소, 빈 우선순위, 시작 시 진단 | [CustomizationTest](../overlay-spring-boot/src/test/java/io/overlay12/boot/CustomizationTest.java) |
| 그룹 비활성화, 클래스 부재, 사용자 빈과 힌트 | [SpringdocConfigurationTest](../overlay-springdoc/src/test/java/io/overlay12/springdoc/SpringdocConfigurationTest.java) |
| 기존 파트너 그룹만 변환 | [CustomGroupTest](../overlay-springdoc/src/test/java/io/overlay12/springdoc/CustomGroupTest.java) |
| 소비자 관점의 버전 호환성 | [검증 스크립트](../scripts/verify-matrix.ps1)와 [실서버 테스트](../samples/petclinic/src/test/java/org/springframework/samples/petclinic/PetClinicOverlayTest.java) |

## 적용 시 유의점

- 원본 Springdoc 문서는 유지된다. 카탈로그에서 경로를 제외해도 실제 REST 라우팅과 접근 권한은 바뀌지 않는다.
- 그룹은 Springdoc이 독립적으로 생성한다. 원본 그룹에만 붙인 기존 커스터마이저가 자동으로 복제되지 않는다. 모든 그룹에 필요한 기존 규칙은 앱에서 별도로 공유한다.
- 공개된 그룹 이름을 기존 `GroupedOpenApi`와 중복시키지 않는다. 기본 그룹을 교체할 때는 [확장 예제](customization.md)를 참고한다.
- `springdoc.paths-to-exclude`를 전역으로 설정하면 개별 그룹의 제외 목록이 무시될 수 있다. PetClinic은 `springdoc.packages-to-scan`으로 컨트롤러 범위를 정하고, 카탈로그 그룹에서 `/api/v2/**`를 제외한다. 실제 응답까지 검사한다.
- 일부 표준 밖의 속성이나 모델이 표현할 수 없는 키는 Springdoc 모델의 재직렬화 과정에서 보존되지 않을 수 있다. 문서 문자열 자체가 필요하면 `OverlayPipeline.applyWithReport`를 사용한다.
- 지원 대상은 Spring Boot 4와 Springdoc 3의 검증된 조합이다. 0.1.0에서 사용한 Boot 3.5와 Springdoc 2는 이 릴리스에서 검증하지 않는다.
