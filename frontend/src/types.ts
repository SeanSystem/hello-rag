export type ChatRole = 'user' | 'assistant';

export interface ChatMessage {
  role: ChatRole;
  content: string;
  createdAt: string;
  sources: SourceSnippet[];
}

export interface ChatSession {
  sessionId: string;
  title: string;
  createdAt: string;
  updatedAt: string;
}

export interface SourceSnippet {
  documentId: string;
  chunkId: string;
  chunkIndex?: number | null;
  title: string;
  snippet: string;
  score?: number | null;
}

export interface ChatRequest {
  sessionId?: string;
  message: string;
}

export interface ChatResponse {
  sessionId: string;
  answer: string;
  sources: SourceSnippet[];
}

export interface ChatStreamMetadata {
  sessionId: string;
  sources: SourceSnippet[];
}

export interface ChatStreamDelta {
  content: string;
}

export interface ChatStreamDone {
  sessionId: string;
}

export interface ChatStreamError {
  message: string;
}

export interface UploadResponse {
  documentId: string;
  filename: string;
  markdownFilename: string;
  mineruTaskId: string;
  chunks: number;
}

export interface StoredDocument {
  documentId: string;
  filename: string;
  markdownFilename: string;
  mineruTaskId: string;
  markdownUrl: string;
  chunkCount: number;
  createdAt: string;
}

export interface StoredDocumentChunk {
  id: string;
  documentId: string;
  chunkIndex: number;
  content: string;
  charCount: number;
}

export interface DocumentChunksResponse {
  document: StoredDocument;
  chunks: StoredDocumentChunk[];
}
