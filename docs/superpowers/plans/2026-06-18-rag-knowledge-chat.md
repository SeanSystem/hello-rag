# RAG Knowledge Chat Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Scaffold a Spring AI RAG knowledge-base chat project with a React frontend.

**Architecture:** Use a monorepo with `backend/` for Spring Boot/Spring AI and `frontend/` for Vite React. The backend exposes chat, history, and upload APIs, keeps conversation memory in process, writes uploaded document chunks into Chroma, and retrieves context for OpenAI-compatible chat completion.

**Tech Stack:** Java 17, Spring Boot, Spring AI OpenAI + Chroma VectorStore, Maven Wrapper, React, Vite, TypeScript, Docker Compose.

---

### Task 1: Repository Foundation

**Files:**
- Create: `.gitignore`
- Create: `README.md`
- Create: `docker-compose.yml`
- Create: `.env.example`
- Create: `docs/superpowers/specs/2026-06-18-rag-knowledge-chat-design.md`

- [x] **Step 1: Write the design spec**
- [x] **Step 2: Initialize git repository**
- [x] **Step 3: Add root ignore, env example, Docker Compose, and README**
- [x] **Step 4: Verify root files are present**

Run: `find . -maxdepth 2 -type f | sort`
Expected: root docs and app files are listed.

### Task 2: Backend Framework

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/main/java/com/example/hellorag/HelloRagApplication.java`
- Create: `backend/src/main/java/com/example/hellorag/config/ApplicationProperties.java`
- Create: `backend/src/main/java/com/example/hellorag/common/ApiError.java`
- Create: `backend/src/main/java/com/example/hellorag/common/GlobalExceptionHandler.java`

- [x] **Step 1: Add Spring Boot/Spring AI dependencies**
- [x] **Step 2: Add typed application configuration**
- [x] **Step 3: Add global error model and exception handler**
- [x] **Step 4: Verify Java sources compile with Maven Wrapper**

Run: `cd backend && ./mvnw -q -DskipTests compile`
Expected: exit code 0.

### Task 3: Chat API and RAG Service

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatController.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatMessageDto.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatRequest.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatResponse.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/SourceSnippet.java`

- [x] **Step 1: Add DTOs for chat requests, responses, messages, and sources**
- [x] **Step 2: Implement in-memory multi-turn session history**
- [x] **Step 3: Implement vector retrieval and RAG prompt assembly**
- [x] **Step 4: Expose chat and history endpoints**

### Task 4: Document Upload and Ingestion

**Files:**
- Create: `backend/src/main/java/com/example/hellorag/document/DocumentController.java`
- Create: `backend/src/main/java/com/example/hellorag/document/DocumentIngestionService.java`
- Create: `backend/src/main/java/com/example/hellorag/document/UploadResponse.java`

- [x] **Step 1: Add multipart upload endpoint**
- [x] **Step 2: Parse text-like files as UTF-8 content**
- [x] **Step 3: Split and persist chunks through VectorStore**
- [x] **Step 4: Return chunk count and document id**

### Task 5: Frontend Workspace

**Files:**
- Create: `frontend/package.json`
- Create: `frontend/index.html`
- Create: `frontend/tsconfig.json`
- Create: `frontend/tsconfig.node.json`
- Create: `frontend/vite.config.ts`
- Create: `frontend/src/main.tsx`
- Create: `frontend/src/App.tsx`
- Create: `frontend/src/App.css`
- Create: `frontend/src/api.ts`
- Create: `frontend/src/types.ts`

- [x] **Step 1: Add Vite React TypeScript setup**
- [x] **Step 2: Add typed API client**
- [x] **Step 3: Build three-pane chat/upload UI**
- [x] **Step 4: Verify frontend build**

Run: `cd frontend && npm install && npm run build`
Expected: exit code 0.

### Task 6: Final Verification

- [x] **Step 1: Run frontend build**
- [x] **Step 2: Run backend compile if Maven Wrapper is available**
- [x] **Step 3: Review git status and report verification evidence**
