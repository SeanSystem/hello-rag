# Rerank Layer Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a SiliconFlow rerank stage using `Qwen/Qwen3-Reranker-8B` after hybrid retrieval and before parent aggregation.

**Architecture:** Keep lexical retrieval, vector retrieval, and RRF fusion as the candidate generation layer. Add an optional rerank service that reorders the fused child chunk candidates through SiliconFlow's `/v1/rerank` API and returns the final topK list to chat assembly.

**Tech Stack:** Spring Boot, RestClient, SiliconFlow rerank API, Spring AI `VectorStore`, JUnit 5, Mockito

---

### Task 1: Add failing rerank tests

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/chat/HybridChunkRetrieverTest.java`
- Create: `backend/src/test/java/com/example/hellorag/chat/SiliconFlowRerankServiceTest.java`

- [ ] Add a test for rerank service request/response mapping.
- [ ] Add a test proving hybrid retrieval uses rerank order when enabled.
- [ ] Add a test proving retrieval falls back to RRF order when rerank is disabled or empty.

### Task 2: Implement rerank service and integrate it

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/chat/RerankService.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/SiliconFlowRerankService.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/HybridChunkRetriever.java`

- [ ] Implement a small rerank abstraction over a list of retrieved child chunks.
- [ ] Call SiliconFlow `/v1/rerank` with `Qwen/Qwen3-Reranker-8B`.
- [ ] Reorder fused candidates using rerank results and keep graceful fallback behavior.

### Task 3: Add configuration and run verification

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- Modify: `backend/src/main/resources/application.yml`

- [ ] Add rerank configuration defaults and wiring.
- [ ] Run targeted tests first.
- [ ] Run the full backend suite and verify the app still starts.
