# Overlay behavior

The engine implements the [Overlay 1.2.0 feature set](https://spec.openapis.org/overlay/v1.2.0.html). It accepts `1.2.x` patch versions. Use `overlay-core` for a Spring-independent processor. It reads JSON and YAML and returns a fresh document on each call.

## Choose an entry point

| Method | Use |
| --- | --- |
| `processor.apply(openApiText, overlayText)` | Apply one overlay to one document with `memory:/openapi.yaml` and `memory:/overlay.yaml` as the retrieval URIs. |
| `processor.validate(overlayText, retrievalUri)` | Check structure, field types, JSONPath syntax, reusable action references and URI syntax. |
| `processor.compile(overlayText, retrievalUri)` | Reuse a validated plan. `baseUri()` returns its effective base. |
| `plan.apply(documentUri, text)` | Apply a plan to an explicitly identified document. |
| `plan.apply(documents)` | Select one candidate from a `Map<URI, String>` using `extends`. |

`OverlayResult.json()` and `yaml()` serialize the result. `reports()` lists each action's zero-based index, selector, effective description and count of distinct matching locations. `unmatched()` returns the reports with zero matches. `documentUri()` identifies the selected input and `overlayUri()` gives the overlay base.

## Document identities

The caller supplies the text and an absolute retrieval URI without a fragment. A relative `$self` resolves against the overlay's retrieval URI. The result becomes the base for `extends`. The engine matches `extends` against each candidate's retrieval URI and its resolved `$self`. A missing or ambiguous match raises `IllegalArgumentException`. Without `extends`, supply exactly one document.

For example, `classpath:/overlays/clinic.yaml` with `extends: ../petclinic-api.yaml` selects `classpath:/petclinic-api.yaml`. The core uses these URIs for identity. It performs no file or network I/O.

A reusable action lives under `components.actions`. Write `$ref: '#/components/actions/commerce'` and supply `target` on the reference. Escape `~` as `~0` and `/` as `~1` within the key. A description on the reference overrides `fields.description`. See the [reusable example](../examples/catalog.yaml).

## Actions

The engine runs actions in order. Each action sees the preceding changes. Use [RFC 9535 JSONPath](https://www.rfc-editor.org/rfc/rfc9535.html) for `target` and `copy`. Bracket notation works for names with hyphens, for example `$['info']['x-catalog']`.

| Target | Effect of an update or copy |
| --- | --- |
| Object | Merge properties recursively. Retain untouched keys, concatenate matching arrays and replace matching primitive values. Incompatible kinds raise an error. |
| Array | Append an object or primitive, or concatenate an array. |
| Primitive | Replace it with another primitive, including `null`. |
| No matches | Succeed without changing the document. The optional Spring strict mode can reject this result. |

A nonempty update or copy selection must contain a single kind of node. An active `copy` must select exactly one source node. The engine takes a copy before changing any target. Under [Action Object](https://spec.openapis.org/overlay/v1.2.0.html#action-object) rules, `remove: true` takes precedence. If an action supplies both `update` and `copy`, neither changes the document.

Within an action the engine processes each location once and removes array elements in descending index order. It rejects deletion of the document root and duplicate action entries. The latter follows the OAI development schema fixtures.

## Scope

- Input must represent JSON-compatible objects. Serialization does not preserve whitespace, YAML comments, anchors or aliases.
- The processor does not validate an entire OpenAPI document, resolve external OpenAPI references or render CommonMark.
- Match counts, source cardinality, target kinds and `extends` resolution depend on the input document. Compilation alone cannot check them.
- Springdoc converts the result back into its OpenAPI model. Use the core output when you must retain fields that model cannot represent.

See [testing](testing.md) for the upstream fixtures and the exact test adaptations.
