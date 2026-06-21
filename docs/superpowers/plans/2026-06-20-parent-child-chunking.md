# Parent Child Chunking Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade document chunking from a single-layer vector chunk model to a parent-child chunk model where child chunks are embedded for retrieval and parent chunks are assembled for answer generation.

**Architecture:** Introduce explicit parent chunk and child chunk domain objects, persist both in H2, and store only child chunks in the vector store with `parentId` metadata. Retrieval continues to search child chunks, then groups results by parent chunk and renders parent context plus child evidence into the chat prompt and source list.

**Tech Stack:** Spring Boot, Spring JDBC, Spring AI VectorStore, H2, JUnit 5, AssertJ, Mockito

---

### Task 1: Parent Child Chunking Domain

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/document/ParentChunkDraft.java`
- Create: `backend/src/main/java/com/example/hellorag/document/ChildChunkDraft.java`
- Create: `backend/src/main/java/com/example/hellorag/document/ChunkingResult.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/MarkdownChunker.java`
- Test: `backend/src/test/java/com/example/hellorag/document/MarkdownChunkerTest.java`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void splitsMarkdownIntoParentAndChildChunks() {
    MarkdownChunker chunker = new MarkdownChunker(220, 80, 20);
    String markdown = """
            # Guide

            ## Install

            Step one is long enough to need its own child chunk. Step one still belongs to install.

            Step two is also long enough to require a separate child chunk while sharing the same parent section.

            ## Usage

            Ask a question and inspect the answer sources.
            """;

    ChunkingResult result = chunker.split(markdown);

    assertThat(result.parents()).hasSize(2);
    assertThat(result.children()).hasSize(3);
    assertThat(result.children().get(0).parentIndex()).isEqualTo(0);
    assertThat(result.children().get(1).parentIndex()).isEqualTo(0);
    assertThat(result.children().get(2).parentIndex()).isEqualTo(1);
    assertThat(result.parents().get(0).headingPath()).isEqualTo("Guide > Install");
}

@Test
void keepsLargeTableChildrenUnderSingleParent() {
    MarkdownChunker chunker = new MarkdownChunker(320, 120, 20);
    String markdown = """
            # Prices

            ## 2026

            | Name | Price | Note |
            | --- | --- | --- |
            | A | 10 | alpha alpha alpha |
            | B | 20 | beta beta beta |
            | C | 30 | gamma gamma gamma |
            | D | 40 | delta delta delta |
            | E | 50 | epsilon epsilon epsilon |
            """;

    ChunkingResult result = chunker.split(markdown);

    assertThat(result.parents()).hasSize(1);
    assertThat(result.children()).hasSizeGreaterThan(1);
    assertThat(result.children())
            .allSatisfy(child -> {
                assertThat(child.parentIndex()).isEqualTo(0);
                assertThat(child.headingPath()).isEqualTo("Prices > 2026");
            });
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -Dtest=MarkdownChunkerTest test`
Expected: FAIL because `ChunkingResult` and new `MarkdownChunker` API do not exist yet.

- [ ] **Step 3: Write minimal implementation**

```java
public record ParentChunkDraft(
        int parentIndex,
        String headingPath,
        String title,
        String content
) {}

public record ChildChunkDraft(
        int chunkIndex,
        int parentIndex,
        int childIndex,
        String headingPath,
        String title,
        String content,
        Integer startOffset,
        Integer endOffset
) {}

public record ChunkingResult(
        List<ParentChunkDraft> parents,
        List<ChildChunkDraft> children
) {}
```

Implement `MarkdownChunker.split(String markdown)` to return `ChunkingResult`, build heading-path-based parent sections first, then split each parent into child chunks using the current paragraph/table/code preservation logic.

- [ ] **Step 4: Run test to verify it passes**

Run: `./mvnw -Dtest=MarkdownChunkerTest test`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/example/hellorag/document/ParentChunkDraft.java \
  backend/src/main/java/com/example/hellorag/document/ChildChunkDraft.java \
  backend/src/main/java/com/example/hellorag/document/ChunkingResult.java \
  backend/src/main/java/com/example/hellorag/document/MarkdownChunker.java \
  backend/src/test/java/com/example/hellorag/document/MarkdownChunkerTest.java
git commit -m "feat: add parent child markdown chunking"
```

### Task 2: Persistence and Ingestion

**Files:**
- Modify: `backend/src/main/resources/schema.sql`
- Create: `backend/src/main/java/com/example/hellorag/document/StoredParentDocumentChunk.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/StoredDocumentChunk.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunkItem.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentChunkRepositoryTest.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void savesAndReadsDocumentsWithParentAndChildChunks() {
    StoredDocument document = new StoredDocument(
            "doc-1",
            "guide.pdf",
            "guide.md",
            "task-1",
            "https://cdn.example/full.md",
            3,
            Instant.parse("2026-06-18T09:00:00Z")
    );
    List<StoredParentDocumentChunk> parents = List.of(
            new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "install body", 12, 2),
            new StoredParentDocumentChunk("parent-2", "doc-1", 1, "Guide > Usage", "Usage", "usage body", 10, 1)
    );
    List<StoredDocumentChunk> children = List.of(
            new StoredDocumentChunk("chunk-1", "doc-1", "parent-1", 0, 0, "Guide > Install", "Install", "child A", 7, null, null),
            new StoredDocumentChunk("chunk-2", "doc-1", "parent-1", 1, 1, "Guide > Install", "Install", "child B", 7, null, null),
            new StoredDocumentChunk("chunk-3", "doc-1", "parent-2", 2, 0, "Guide > Usage", "Usage", "child C", 7, null, null)
    );

    repository.save(document, parents, children);

    assertThat(repository.findParentChunksByDocumentId("doc-1")).containsExactlyElementsOf(parents);
    assertThat(repository.findChunksByDocumentId("doc-1")).containsExactlyElementsOf(children);
}
```

```java
@Test
@SuppressWarnings("unchecked")
void storesParentAndChildChunksAndEmbedsOnlyChildren() throws Exception {
    // existing setup...

    UploadResponse response = service.ingest(file);

    verify(vectorStore).add(captor.capture());
    assertThat(captor.getValue()).hasSize(3);
    assertThat(captor.getValue())
            .allSatisfy(document -> assertThat(document.getMetadata()).containsKeys("parentId", "parentIndex", "childIndex"));

    verify(repository).save(documentCaptor.capture(), parentCaptor.capture(), childCaptor.capture());
    assertThat(parentCaptor.getValue()).hasSize(2);
    assertThat(childCaptor.getValue()).hasSize(3);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -Dtest=DocumentChunkRepositoryTest,DocumentIngestionServiceTest test`
Expected: FAIL because schema, repository API, and ingestion flow do not support parent chunks.

- [ ] **Step 3: Write minimal implementation**

```java
public record StoredParentDocumentChunk(
        String id,
        String documentId,
        int parentIndex,
        String headingPath,
        String title,
        String content,
        int charCount,
        int childCount
) {}
```

Add `rag_document_parent_chunks`, extend `rag_document_chunks` with `parent_id`, `child_index`, `heading_path`, `title`, `start_offset`, `end_offset`, and update repository `save(...)` to persist parents first, children second. Update ingestion to map `ChunkingResult.parents()` and `children()` into stored records, but add only child chunks to `vectorStore`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./mvnw -Dtest=DocumentChunkRepositoryTest,DocumentIngestionServiceTest test`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/resources/schema.sql \
  backend/src/main/java/com/example/hellorag/document/StoredParentDocumentChunk.java \
  backend/src/main/java/com/example/hellorag/document/StoredDocumentChunk.java \
  backend/src/main/java/com/example/hellorag/document/DocumentChunkItem.java \
  backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java \
  backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java \
  backend/src/test/java/com/example/hellorag/document/DocumentChunkRepositoryTest.java \
  backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java
git commit -m "feat: persist parent child document chunks"
```

### Task 3: Retrieval Assembly and Source Presentation

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/chat/SourceSnippet.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunksResponse.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentController.java`
- Test: `backend/src/test/java/com/example/hellorag/chat/ChatServiceTest.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentControllerTest.java`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void groupsRetrievedChildrenByParentBeforeBuildingPrompt() {
    Document childOne = new Document("child one", Map.of(
            "documentId", "doc-1",
            "chunkId", "chunk-1",
            "chunkIndex", 0,
            "parentId", "parent-1",
            "parentIndex", 0,
            "childIndex", 0,
            "title", "Install",
            "headingPath", "Guide > Install"
    ));
    Document childTwo = new Document("child two", Map.of(
            "documentId", "doc-1",
            "chunkId", "chunk-2",
            "chunkIndex", 1,
            "parentId", "parent-1",
            "parentIndex", 0,
            "childIndex", 1,
            "title", "Install",
            "headingPath", "Guide > Install"
    ));

    when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(childOne, childTwo));
    when(repository.findParentChunksByIds(List.of("parent-1"))).thenReturn(List.of(
            new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "full parent context", 19, 2)
    ));

    ChatResponse response = service.chat(new ChatRequest(null, "how to install"));

    assertThat(response.sources()).hasSize(1);
    assertThat(response.sources().get(0).snippet()).contains("child one");
    verify(chatClientCall).user(contains("full parent context"));
}
```

```java
@Test
void returnsParentAndChildChunksForDocumentDetails() throws Exception {
    mockMvc.perform(get("/api/documents/doc-1/chunks"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.parents", hasSize(2)))
            .andExpect(jsonPath("$.chunks", hasSize(3)));
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -Dtest=ChatServiceTest,DocumentControllerTest test`
Expected: FAIL because chat retrieval still treats child chunks as final context and document details do not expose parent chunks.

- [ ] **Step 3: Write minimal implementation**

```java
public record SourceSnippet(
        String documentId,
        String parentId,
        String chunkId,
        Integer parentIndex,
        Integer chunkIndex,
        Integer childIndex,
        String title,
        String headingPath,
        String snippet,
        Double score
) {}
```

Update `ChatService` to:
- retrieve child chunk hits
- collect distinct `parentId`s in hit order
- fetch parent chunks from repository
- render one source block per parent chunk
- keep child snippet text as evidence excerpt

Update `DocumentChunksResponse` to expose `parents` and `chunks`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./mvnw -Dtest=ChatServiceTest,DocumentControllerTest test`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/example/hellorag/chat/SourceSnippet.java \
  backend/src/main/java/com/example/hellorag/chat/ChatService.java \
  backend/src/main/java/com/example/hellorag/document/DocumentChunksResponse.java \
  backend/src/main/java/com/example/hellorag/document/DocumentController.java \
  backend/src/test/java/com/example/hellorag/chat/ChatServiceTest.java \
  backend/src/test/java/com/example/hellorag/document/DocumentControllerTest.java
git commit -m "feat: assemble chat context from parent chunks"
```

### Task 4: Configuration and Regression Verification

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- Modify: `backend/src/main/resources/application.yml`
- Test: `backend/src/test/java/com/example/hellorag/document/MarkdownChunkerTest.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java`

- [ ] **Step 1: Write the failing tests**

```java
@Test
void preservesLegacyChunkSettingsAsChildDefaults() {
    ApplicationProperties properties = new ApplicationProperties(4, 12, 1200, 150, 2200, 0, null);

    assertThat(properties.childChunkSize()).isEqualTo(1200);
    assertThat(properties.childChunkOverlap()).isEqualTo(150);
    assertThat(properties.parentChunkSize()).isEqualTo(2200);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `./mvnw -Dtest=MarkdownChunkerTest,DocumentIngestionServiceTest test`
Expected: FAIL because parent chunk configuration is not represented yet.

- [ ] **Step 3: Write minimal implementation**

```java
public record ApplicationProperties(
        int topK,
        int maxHistoryMessages,
        int childChunkSize,
        int childChunkOverlap,
        int parentChunkSize,
        int parentChunkOverlap,
        MineruProperties mineru
) {}
```

Update wiring so `DocumentIngestionService` creates `MarkdownChunker(parentChunkSize, childChunkSize, childChunkOverlap)` and add matching keys in `application.yml`.

- [ ] **Step 4: Run test to verify it passes**

Run: `./mvnw test`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java \
  backend/src/main/resources/application.yml \
  backend/src/test/java/com/example/hellorag/document/MarkdownChunkerTest.java \
  backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java
git commit -m "feat: configure parent child chunking"
```
