import type {
  ChatMessage,
  ChatRequest,
  ChatResponse,
  ChatSession,
  ChatStreamDelta,
  ChatStreamDone,
  ChatStreamError,
  ChatStreamMetadata,
  DocumentChunksResponse,
  StoredDocument,
  UploadResponse
} from './types';

interface ChatStreamHandlers {
  onMetadata?: (metadata: ChatStreamMetadata) => void;
  onDelta?: (delta: ChatStreamDelta) => void;
  onDone?: (done: ChatStreamDone) => void;
  onError?: (error: ChatStreamError) => void;
}

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  const response = await fetch(url, options);
  if (!response.ok) {
    const payload = await response.json().catch(() => null);
    throw new Error(payload?.message ?? `Request failed with status ${response.status}`);
  }
  return response.json() as Promise<T>;
}

export function sendChatMessage(payload: ChatRequest): Promise<ChatResponse> {
  return request<ChatResponse>('/api/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json'
    },
    body: JSON.stringify(payload)
  });
}

export async function streamChatMessage(payload: ChatRequest, handlers: ChatStreamHandlers): Promise<void> {
  const response = await fetch('/api/chat/stream', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream'
    },
    body: JSON.stringify(payload)
  });

  if (!response.ok) {
    const errorPayload = await response.json().catch(() => null);
    throw new Error(errorPayload?.message ?? `Request failed with status ${response.status}`);
  }
  if (!response.body) {
    throw new Error('Stream response body is empty');
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  while (true) {
    const { value, done } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    buffer = buffer.replace(/\r\n/g, '\n');
    const events = buffer.split('\n\n');
    buffer = events.pop() ?? '';
    for (const eventText of events) {
      dispatchSseEvent(eventText, handlers);
    }
  }

  buffer += decoder.decode();
  if (buffer.trim().length > 0) {
    dispatchSseEvent(buffer, handlers);
  }
}

function dispatchSseEvent(eventText: string, handlers: ChatStreamHandlers) {
  const lines = eventText.split('\n');
  let eventName = 'message';
  const dataLines: string[] = [];

  for (const line of lines) {
    if (line.startsWith(':')) continue;
    if (line.startsWith('event:')) {
      eventName = line.slice('event:'.length).trim();
      continue;
    }
    if (line.startsWith('data:')) {
      dataLines.push(line.slice('data:'.length).trimStart());
    }
  }

  if (dataLines.length === 0) {
    return;
  }

  const payload = JSON.parse(dataLines.join('\n'));
  if (eventName === 'metadata') {
    handlers.onMetadata?.(payload as ChatStreamMetadata);
  } else if (eventName === 'delta') {
    handlers.onDelta?.(payload as ChatStreamDelta);
  } else if (eventName === 'done') {
    handlers.onDone?.(payload as ChatStreamDone);
  } else if (eventName === 'error') {
    const error = payload as ChatStreamError;
    handlers.onError?.(error);
    throw new Error(error.message);
  }
}

export function fetchConversation(sessionId: string): Promise<ChatMessage[]> {
  return request<ChatMessage[]>(`/api/conversations/${encodeURIComponent(sessionId)}`);
}

export function fetchConversations(): Promise<ChatSession[]> {
  return request<ChatSession[]>('/api/conversations');
}

export function uploadDocument(file: File): Promise<UploadResponse> {
  const body = new FormData();
  body.append('file', file);

  return request<UploadResponse>('/api/documents/upload', {
    method: 'POST',
    body
  });
}

export function fetchDocuments(): Promise<StoredDocument[]> {
  return request<StoredDocument[]>('/api/documents');
}

export function fetchDocumentChunks(documentId: string): Promise<DocumentChunksResponse> {
  return request<DocumentChunksResponse>(`/api/documents/${encodeURIComponent(documentId)}/chunks`);
}
