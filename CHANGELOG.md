# Changelog

All notable changes to OpenAPI Overlay for Java are documented here.

This changelog follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/), and this project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Support API catalog indexes that contain only links to child catalogs, in Java and Spring Boot.
- Automated Gradle and Spring compatibility checks for pull requests, plus JitPack artifact verification for release tags.

### Fixed

- Group equivalent custom relation URIs in one array per API catalog anchor. Readers that previously looked up separate keys should use the first relation's ASCII spelling.

- Reject malformed API catalog link media types in Java and Spring Boot while preserving valid names and existing parameterized hints.

- Report the missing JSONPath function argument and its position instead of a Java index error when a selector ends after an opening parenthesis or comma.

- Reject duplicate API endpoints and child catalogs when Unicode and percent-encoded paths produce the same published address.
- Resolve absolute JSONPath queries in nested filters from the original document root.
- Reject duplicate overlay actions whose numbers differ only in representation, without changing the applied values.
- Accept reusable action references with relative paths that resolve to the same overlay document.
- Treat unescaped opening brackets inside I-Regexp character classes as non-matching JSONPath patterns.
- Reject non-ASCII hexadecimal digits in JSONPath Unicode escapes.
- Reject unpaired UTF-16 surrogates in quoted JSONPath strings while preserving valid supplementary characters.

## [0.2.2] - 2026-12-17

### Fixed

- Resolve and verify source JARs published by JitPack for the library modules.

## [0.2.1] - 2026-12-17

### Changed

- Build the libraries and sample applications with Gradle Kotlin DSL. Use the Gradle Wrapper for repository builds.

## [0.2.0] - 2026-12-17

### Added

- Apply OpenAPI Overlay 1.2.0 to JSON and YAML documents from Java 17.
- Publish an additional, overlaid OpenAPI document with the Spring Boot 4 and Springdoc 3 integration.
- Build and serve an optional RFC 9727 API catalog.

[Unreleased]: https://github.com/brody-0125/openapi-overlay-java/compare/0.2.2...main
[0.2.2]: https://github.com/brody-0125/openapi-overlay-java/compare/0.2.1...0.2.2
[0.2.1]: https://github.com/brody-0125/openapi-overlay-java/compare/0.2.0...0.2.1
[0.2.0]: https://github.com/brody-0125/openapi-overlay-java/releases/tag/0.2.0
