# Backend Package Restructure Design

## Goal

Reorganize the Spring Boot backend Java packages so classes are grouped by module and responsibility instead of collecting unrelated controllers, services, DTOs, integrations, and domain records in the same package.

## Scope

Only Java package structure changes are in scope. Runtime behavior, API routes, database schema, frontend code, Maven dependencies, and configuration semantics stay unchanged.

## Architecture

Keep the current business modules `document`, `chat`, and `embedding`. Inside each module, split classes by responsibility:

- `api`: REST controllers and request/response DTOs.
- `application`: orchestration services.
- `domain`: persisted records and core value records.
- `repository`: persistence adapters.
- focused capability packages such as `chunking`, `markdown`, `image`, `retrieval`, `rerank`, and `integration`.

Shared errors move from `common` to `common.error`. `ApplicationProperties` remains in the existing top-level `config` package to avoid unnecessary churn.

## Target Packages

```text
com.example.hellorag
  common/error
  config
  document/api
  document/application
  document/domain
  document/repository
  document/chunking
  document/markdown
  document/image
  document/integration/mineru
  document/integration/upload
  document/config
  chat/api
  chat/application
  chat/conversation
  chat/retrieval
  chat/rerank
  embedding/config
  embedding/provider
```

## Testing

Add a package-structure test that asserts representative public classes live in the new packages. Run it before migration to verify it fails, then run the full backend test suite after migration.

