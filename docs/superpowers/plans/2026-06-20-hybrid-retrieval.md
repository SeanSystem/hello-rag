# Hybrid Retrieval Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add BM25-style lexical retrieval plus vector retrieval fused by RRF before parent-chunk context assembly.

**Architecture:** Introduce a local lexical retriever over persisted child chunks, merge lexical and vector ranked candidates through RRF, and keep the existing parent-context building flow unchanged after fusion.

**Tech Stack:** Spring Boot, Spring AI `VectorStore`, H2/JdbcClient persistence, JUnit 5, Mockito

---

### Task 1: Add failing retrieval tests

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/chat/ChatServiceTest.java`
- Create: `backend/src/test/java/com/example/hellorag/chat/LexicalChunkSearchServiceTest.java`

- [ ] Add tests for lexical retrieval ranking and hybrid parent aggregation.
- [ ] Run targeted tests to confirm they fail for missing lexical/RRF behavior.

### Task 2: Implement lexical retrieval and RRF fusion

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/chat/LexicalChunkSearchService.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/HybridChunkRetriever.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java`

- [ ] Add repository method(s) needed to load stored child chunks for lexical search.
- [ ] Implement BM25-style scoring with lightweight tokenization.
- [ ] Implement RRF merge keyed by `chunkId`.
- [ ] Update chat retrieval flow to use fused child matches before parent aggregation.

### Task 3: Add configuration and verify

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- Modify: `backend/src/main/resources/application.yml`

- [ ] Add hybrid retrieval configuration with sensible defaults.
- [ ] Run targeted tests, then full backend test suite.
- [ ] Review logs/output and summarize final behavior.
