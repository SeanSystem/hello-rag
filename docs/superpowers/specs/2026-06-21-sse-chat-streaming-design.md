# SSE Chat Streaming Design

## Goal

Make chat answers stream to the browser with Server-Sent Events while keeping the existing JSON chat endpoint available for compatibility.

## Approach

Add `POST /api/chat/stream` with `text/event-stream` output. The endpoint uses Spring MVC `SseEmitter`, reuses the current RAG retrieval and prompt assembly, and streams model output from Spring AI `ChatClient.stream().content()`.

The existing `POST /api/chat` endpoint stays unchanged from the caller's point of view. The frontend chat form switches to the stream endpoint and incrementally appends assistant deltas as they arrive.

## SSE Contract

- `metadata`: sent once before answer tokens, with `sessionId` and `sources`
- `delta`: sent for every answer text fragment, with `content`
- `done`: sent after persistence succeeds
- `error`: sent if the stream fails after the connection starts

## Backend Flow

1. Resolve or create the session id.
2. Retrieve matching chunks and parent contexts.
3. Build sources and prompt.
4. Send `metadata`.
5. Stream model text fragments as `delta` events and accumulate the full answer.
6. Persist user and assistant messages with the accumulated answer and sources.
7. Send `done` and complete the emitter.

## Frontend Flow

The React API layer exposes `streamChatMessage(payload, handlers)`. It sends a `POST` request, parses the SSE response stream, and calls handlers for metadata, deltas, done, and errors. `App.tsx` creates an optimistic assistant message immediately after metadata arrives and updates that message as chunks are received.

## Error Handling

Validation failures before streaming still return normal HTTP errors. Runtime stream failures send an `error` event when possible and complete the emitter with error. The frontend displays the error message and stops the sending state.

## Testing

Backend controller tests verify the stream endpoint returns `text/event-stream` and emits metadata, delta, and done events. Service tests verify streaming persists the accumulated assistant answer.

Frontend verification uses TypeScript build to catch API and state update regressions.
