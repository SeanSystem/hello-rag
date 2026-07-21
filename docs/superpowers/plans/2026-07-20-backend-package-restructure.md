# Backend Package Restructure Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move backend Java classes into clearer module-responsibility packages without changing runtime behavior.

**Architecture:** Keep the existing Spring Boot single Maven module and current business boundaries. Split each business package into `api`, `application`, `domain`, `repository`, integration, and focused capability subpackages.

**Tech Stack:** Java 17, Spring Boot 3.4.5, Spring AI 1.0.0, Maven, JUnit 5.

## Global Constraints

- Do not change REST paths, request/response shapes, database schema, model configuration, or frontend code.
- Keep `ApplicationProperties` in `com.example.hellorag.config`.
- Update test packages to mirror production packages where practical.
- Verify with `cd backend && ./mvnw test`.

---

### Task 1: Add Package Structure Guard

**Files:**
- Create: `backend/src/test/java/com/example/hellorag/PackageStructureTest.java`

**Interfaces:**
- Consumes: expected class names in target packages.
- Produces: a JUnit test that fails before the package migration and passes after it.

- [ ] **Step 1: Write the failing test**

```java
package com.example.hellorag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class PackageStructureTest {

    @Test
    void representativeBackendClassesLiveInResponsibilityPackages() {
        assertClassExists("com.example.hellorag.document.api.DocumentController");
        assertClassExists("com.example.hellorag.document.application.DocumentIngestionService");
        assertClassExists("com.example.hellorag.document.repository.DocumentChunkRepository");
        assertClassExists("com.example.hellorag.document.integration.mineru.MineruMarkdownClient");
        assertClassExists("com.example.hellorag.document.image.DocumentImageUnderstandingService");
        assertClassExists("com.example.hellorag.chat.application.ChatService");
        assertClassExists("com.example.hellorag.chat.retrieval.HybridChunkRetriever");
        assertClassExists("com.example.hellorag.chat.rerank.RerankService");
        assertClassExists("com.example.hellorag.embedding.provider.OpenAiCompatibleEmbeddingModel");
        assertClassExists("com.example.hellorag.common.error.GlobalExceptionHandler");
    }

    private void assertClassExists(String className) {
        assertDoesNotThrow(() -> Class.forName(className), className);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `cd backend && ./mvnw -Dtest=PackageStructureTest test`

Expected: FAIL because the target packages do not exist yet.

### Task 2: Move Production Classes

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/**/*.java`

**Interfaces:**
- Consumes: current classes under `document`, `chat`, `embedding`, and `common`.
- Produces: the target package layout from the design spec.

- [ ] **Step 1: Move files into target directories**

Use filesystem moves that preserve filenames.

- [ ] **Step 2: Update package declarations**

Each moved class declares the target package matching its directory.

- [ ] **Step 3: Update imports**

All references use the new package names. Spring component scanning still starts from `com.example.hellorag`.

### Task 3: Move Test Classes And Verify

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/**/*.java`

**Interfaces:**
- Consumes: migrated production package names.
- Produces: tests that compile against the new package layout.

- [ ] **Step 1: Move tests to mirror target packages**

For example, `MarkdownChunkerTest` moves to `document/chunking`, and `HybridChunkRetrieverTest` moves to `chat/retrieval`.

- [ ] **Step 2: Run package guard**

Run: `cd backend && ./mvnw -Dtest=PackageStructureTest test`

Expected: PASS.

- [ ] **Step 3: Run full backend tests**

Run: `cd backend && ./mvnw test`

Expected: BUILD SUCCESS.

