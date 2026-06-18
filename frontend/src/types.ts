export type ChatRole = 'user' | 'assistant';

export interface ChatMessage {
  role: ChatRole;
  content: string;
  createdAt: string;
}

export interface SourceSnippet {
  documentId: string;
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

export interface UploadResponse {
  documentId: string;
  filename: string;
  markdownFilename: string;
  mineruTaskId: string;
  chunks: number;
}
