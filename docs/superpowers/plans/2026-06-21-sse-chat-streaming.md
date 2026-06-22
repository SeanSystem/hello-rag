# SSE Chat Streaming Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Add an SSE chat endpoint and make the frontend render answer text incrementally.

**Architecture:** Keep the existing blocking JSON chat endpoint. Extract shared RAG preparation and persistence in `ChatService`, then add a streaming method consumed by `ChatController` through `SseEmitter`. Add a browser-side SSE parser around `fetch` because native `EventSource` cannot send a JSON POST body.

**Tech Stack:** Spring Boot MVC, Spring AI `ChatClient.stream().content()`, React, TypeScript, Fetch streams.

---

### Task 1: Backend SSE Contract

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/chat/ChatControllerTest.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatController.java`
- Create: `backend/src/main/java/com/example/hellorag/chat/ChatStreamEvent.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`

- [x] Add failing controller coverage for `POST /api/chat/stream` producing `text/event-stream`.
- [x] Run the focused controller test and confirm it fails because the endpoint is missing.
- [x] Add `ChatStreamEvent` records for `metadata`, `delta`, `done`, and `error` payloads.
- [x] Add `ChatController.streamChat()` returning `SseEmitter` and delegating to `ChatService.streamChat()`.
- [x] Run the focused controller test and confirm it passes.

### Task 2: Backend Streaming Service

**Files:**
- Modify: `backend/src/test/java/com/example/hellorag/chat/ChatServiceTest.java`
- Modify: `backend/src/main/java/com/example/hellorag/chat/ChatService.java`

- [x] Add failing service coverage that stubs `chatClient.stream().content()` and verifies persisted assistant text is the concatenation of deltas.
- [x] Run the focused service test and confirm it fails because streaming is not implemented.
- [x] Extract shared RAG request preparation from `chat()` into a private helper.
- [x] Implement `streamChat()` with `SseEmitter`, delta accumulation, persistence, and error events.
- [x] Run the focused service test and confirm it passes.

### Task 3: Frontend Streaming Client

**Files:**
- Modify: `frontend/src/types.ts`
- Modify: `frontend/src/api.ts`
- Modify: `frontend/src/App.tsx`

- [x] Add TypeScript types for stream metadata, delta, done, and error events.
- [x] Implement `streamChatMessage()` using `fetch` plus a small SSE parser.
- [x] Replace the chat submit flow with stream handlers that append deltas to the active assistant message.
- [x] Run the frontend TypeScript build and fix any typing issues.

### Task 4: Verification

**Files:**
- Modify as needed based on verification findings only.

- [x] Run backend chat tests.
- [x] Run frontend build.
- [x] Check `git diff` for scoped changes.
