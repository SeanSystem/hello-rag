# Persistent Document Chunks Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Persist uploaded document records and their Markdown chunks, expose APIs to inspect chunks, and add a frontend view for uploaded document chunk details.

**Architecture:** Add H2 file-backed persistence for document metadata and chunk content. During ingestion, generate a stable `chunkId` per chunk, write the same `chunkId` into both H2 and Milvus metadata, and expose read-only document/chunk APIs for the frontend. The frontend keeps the current three-column app layout and adds an uploaded document list plus a chunk detail view.

**Tech Stack:** Spring Boot JDBC with H2, Spring AI MilvusVectorStore, React + TypeScript + Vite, focused JUnit tests.

---

### Task 1: Backend Persistence Model

**Files:**
- Modify: `backend/pom.xml`
- Modify: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/resources/schema.sql`
- Create: `backend/src/main/java/com/example/hellorag/document/StoredDocument.java`
- Create: `backend/src/main/java/com/example/hellorag/document/StoredDocumentChunk.java`
- Create: `backend/src/main/java/com/example/hellorag/document/DocumentChunkRepository.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentChunkRepositoryTest.java`

- [ ] Add JDBC and H2 dependencies.
- [ ] Add file-backed datasource configuration.
- [ ] Create tables `rag_documents` and `rag_document_chunks`.
- [ ] Implement repository save/list/find methods.
- [ ] Verify repository with `@JdbcTest`.

### Task 2: Ingestion Metadata And APIs

**Files:**
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java`
- Modify: `backend/src/main/java/com/example/hellorag/document/DocumentController.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/SourceSnippet.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`
- Modify: `backend/src/test/java/com/example/hellorag/document/DocumentIngestionServiceTest.java`
- Test: `backend/src/test/java/com/example/hellorag/document/DocumentControllerTest.java`

- [ ] Write a failing ingestion test proving H2 chunks and Milvus metadata share the same `chunkId`.
- [ ] Update ingestion to save document/chunks before vector store write and include `chunkId`/`chunkIndex` in Milvus metadata.
- [ ] Add `GET /api/documents` and `GET /api/documents/{documentId}/chunks`.
- [ ] Include `chunkId` and `chunkIndex` in source snippets for traceability.
- [ ] Verify backend tests.

### Task 3: Frontend Chunk Viewer

**Files:**
- Modify: `frontend/src/types.ts`
- Modify: `frontend/src/api.ts`
- Modify: `frontend/src/App.tsx`
- Modify: `frontend/src/App.css`

- [ ] Add document/chunk TypeScript types and API calls.
- [ ] Load document list on app start and after upload.
- [ ] Add an uploaded document list to the knowledge panel.
- [ ] Add a chunk detail view with chunk index, char count, chunkId, and Markdown content.
- [ ] Verify frontend build.

### Task 4: Final Verification

**Files:**
- Existing project files only.

- [ ] Run `cd backend && ./mvnw -q test`.
- [ ] Run `cd frontend && npm run build`.
- [ ] Restart backend.
- [ ] Verify `GET /api/documents` returns JSON.
- [ ] Commit the completed change.
