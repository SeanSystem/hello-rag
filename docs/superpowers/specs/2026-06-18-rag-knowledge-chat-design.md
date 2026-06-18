# RAG Knowledge Chat Design

## Goal

Build a starter RAG knowledge-base Q&A project with separated Spring AI backend and React frontend. The first version should be easy to run locally, support multi-turn chat, accept document uploads, and keep model/provider details configurable through OpenAI-compatible environment variables.

## Architecture

The repository is a monorepo with `backend/` and `frontend/`. The backend owns ingestion, vector search, chat memory, and RAG prompt orchestration. The frontend owns the chat workspace, session selection, document upload, and answer source display.

The backend uses Spring Boot, Spring AI OpenAI-compatible chat and embedding clients, and Spring AI's `VectorStore` abstraction. Milvus Standalone runs from Docker Compose for local development. Conversation history is initially in memory so the framework remains lightweight; it can later move to JDBC or Redis without changing the REST contract.

## Backend Components

- `ChatController`: REST entry point for chat and session history.
- `ChatService`: keeps short-term session messages, retrieves related documents, builds RAG prompts, and returns source snippets.
- `DocumentController`: REST entry point for file upload.
- `DocumentIngestionService`: sends uploaded files to MinerU, receives Markdown output, splits Markdown content, attaches metadata, and writes documents into `VectorStore`.
- `ApplicationProperties`: typed configuration for retrieval limits and model names.
- `GlobalExceptionHandler`: consistent JSON error responses.

## Frontend Components

- `App.tsx`: main three-pane RAG workspace.
- `api.ts`: typed REST client for chat, history, and upload.
- `types.ts`: shared frontend request and response types.
- `App.css`: responsive application styling focused on operational clarity.

## REST Contract

- `POST /api/chat` accepts `{ "sessionId": "optional-id", "message": "question" }`.
- `POST /api/documents/upload` accepts multipart field `file`.
- `GET /api/conversations/{sessionId}` returns the in-memory message history for that session.

Chat responses include a `sessionId`, assistant `answer`, and `sources` array containing title, text snippet, and similarity score if available.

## Local Development

Users start Milvus through `docker compose up -d milvus-standalone`, configure OpenAI-compatible settings through environment variables, start the backend with Maven Wrapper, and start the frontend with npm. The frontend proxies `/api` requests to the backend.

## Error Handling

The backend returns consistent `ApiError` JSON with timestamp, status, error, and message. Upload rejects empty files. Chat rejects empty messages. Provider/vector-store failures surface as 5xx errors with concise messages.

## Testing

Backend tests cover request validation and service behavior through Spring MVC and unit tests. Frontend verification covers TypeScript compilation and production build.
