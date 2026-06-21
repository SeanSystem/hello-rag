import type { ChatMessage, ChatRequest, ChatResponse, ChatSession, DocumentChunksResponse, StoredDocument, UploadResponse } from './types';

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
