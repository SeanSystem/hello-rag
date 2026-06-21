# RAG Pipeline Logging Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add request-scoped pipeline logs so one chat request can be traced across the full RAG execution path.

**Architecture:** Keep the current service structure and add lightweight INFO logs at each major node. Use `sessionId` as the trace key so retrieval, parent aggregation, prompt assembly, LLM call, and persistence logs can be correlated without introducing a new tracing framework.

**Tech Stack:** Spring Boot, SLF4J, JUnit 5, Spring Boot test output capture, Mockito

---

### Task 1: Add failing tests for pipeline logging

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/chat/ChatServiceTest.java`
- Modify: `backend/src/test/java/com/example/hellorag/chat/HybridChunkRetrieverTest.java`

- [ ] Add a failing test that expects `ChatService` to log request start, parent aggregation, prompt assembly, LLM completion, and persistence using the same `sessionId`.
- [ ] Add a failing test that expects `HybridChunkRetriever` to log vector retrieval, lexical retrieval, RRF fusion, and rerank completion for one retrieval call.
- [ ] Run the targeted test command and verify the new assertions fail for missing log lines.

### Task 2: Implement request-scoped RAG node logs

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/HybridChunkRetriever.java`

- [ ] Add request-start and request-end logs in `ChatService` keyed by `sessionId`.
- [ ] Add parent aggregation and prompt assembly logs in `ChatService` with counts and elapsed time.
- [ ] Add an overload or equivalent path in `HybridChunkRetriever` so retrieval logs can include `sessionId`.
- [ ] Log vector retrieval, lexical retrieval, RRF fusion, rerank invocation, and retrieval finish in `HybridChunkRetriever`.

### Task 3: Verify and restart

**Files:**
- No file changes expected

- [ ] Run targeted chat logging tests and verify they pass.
- [ ] Run the full backend suite and verify it stays green.
- [ ] Restart the backend and confirm the application still starts on port `8080`.
