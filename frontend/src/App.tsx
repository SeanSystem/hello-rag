import { FormEvent, useEffect, useMemo, useState } from 'react';
import { FileText, Layers, Loader2, MessageSquarePlus, MessagesSquare, Send, Upload } from 'lucide-react';
import { fetchDocumentChunks, fetchDocuments, sendChatMessage, uploadDocument } from './api';
import type { ChatMessage, DocumentChunksResponse, SourceSnippet, StoredDocument, UploadResponse } from './types';

interface SessionSummary {
  id: string;
  title: string;
  updatedAt: string;
}

type ActiveModule = 'chat' | 'documents';

function nowIso() {
  return new Date().toISOString();
}

function shortSession(sessionId: string) {
  return sessionId.slice(0, 8);
}

export default function App() {
  const [activeModule, setActiveModule] = useState<ActiveModule>('chat');
  const [sessions, setSessions] = useState<SessionSummary[]>([]);
  const [activeSessionId, setActiveSessionId] = useState<string | undefined>();
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [sources, setSources] = useState<SourceSnippet[]>([]);
  const [input, setInput] = useState('');
  const [isSending, setIsSending] = useState(false);
  const [isUploading, setIsUploading] = useState(false);
  const [isLoadingDocuments, setIsLoadingDocuments] = useState(false);
  const [isLoadingChunks, setIsLoadingChunks] = useState(false);
  const [uploadResult, setUploadResult] = useState<UploadResponse | null>(null);
  const [documents, setDocuments] = useState<StoredDocument[]>([]);
  const [selectedDocumentId, setSelectedDocumentId] = useState<string | null>(null);
  const [chunkDetail, setChunkDetail] = useState<DocumentChunksResponse | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canSend = input.trim().length > 0 && !isSending;

  const activeTitle = useMemo(() => {
    if (!activeSessionId) return '新会话';
    return sessions.find((session) => session.id === activeSessionId)?.title ?? `会话 ${shortSession(activeSessionId)}`;
  }, [activeSessionId, sessions]);

  useEffect(() => {
    void loadDocuments();
  }, []);

  async function loadDocuments(selectDocumentId?: string) {
    setIsLoadingDocuments(true);
    try {
      const response = await fetchDocuments();
      setDocuments(response);
      const nextSelectedId = selectDocumentId ?? selectedDocumentId;
      if (nextSelectedId && response.some((document) => document.documentId === nextSelectedId)) {
        await loadDocumentChunks(nextSelectedId);
      } else if (!nextSelectedId) {
        setChunkDetail(null);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : '文档列表加载失败');
    } finally {
      setIsLoadingDocuments(false);
    }
  }

  async function loadDocumentChunks(documentId: string) {
    setSelectedDocumentId(documentId);
    setIsLoadingChunks(true);
    setError(null);
    try {
      const response = await fetchDocumentChunks(documentId);
      setChunkDetail(response);
    } catch (err) {
      setError(err instanceof Error ? err.message : '切块内容加载失败');
    } finally {
      setIsLoadingChunks(false);
    }
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!canSend) return;

    const question = input.trim();
    setInput('');
    setIsSending(true);
    setError(null);

    const optimisticUserMessage: ChatMessage = {
      role: 'user',
      content: question,
      createdAt: nowIso()
    };
    setMessages((current) => [...current, optimisticUserMessage]);

    try {
      const response = await sendChatMessage({
        sessionId: activeSessionId,
        message: question
      });

      const assistantMessage: ChatMessage = {
        role: 'assistant',
        content: response.answer,
        createdAt: nowIso()
      };

      setActiveSessionId(response.sessionId);
      setMessages((current) => [...current, assistantMessage]);
      setSources(response.sources);
      setSessions((current) => upsertSession(current, response.sessionId, question));
    } catch (err) {
      setError(err instanceof Error ? err.message : '发送失败');
    } finally {
      setIsSending(false);
    }
  }

  async function handleUpload(file: File | undefined) {
    if (!file) return;
    setIsUploading(true);
    setError(null);
    try {
      const response = await uploadDocument(file);
      setUploadResult(response);
      setActiveModule('documents');
      await loadDocuments(response.documentId);
    } catch (err) {
      setError(err instanceof Error ? err.message : '上传失败');
    } finally {
      setIsUploading(false);
    }
  }

  function startNewSession() {
    setActiveSessionId(undefined);
    setMessages([]);
    setSources([]);
    setError(null);
  }

  return (
    <main className="app-shell">
      <aside className="sidebar" aria-label="应用导航">
        <div className="brand">
          <div className="brand-mark">R</div>
          <div>
            <h1>Hello RAG</h1>
            <p>知识库问答</p>
          </div>
        </div>

        <nav className="module-nav" aria-label="模块导航">
          <button
            className={activeModule === 'chat' ? 'module-button active' : 'module-button'}
            type="button"
            onClick={() => setActiveModule('chat')}
          >
            <MessagesSquare size={18} aria-hidden="true" />
            <span>问答</span>
          </button>
          <button
            className={activeModule === 'documents' ? 'module-button active' : 'module-button'}
            type="button"
            onClick={() => setActiveModule('documents')}
          >
            <Layers size={18} aria-hidden="true" />
            <span>文档管理</span>
          </button>
        </nav>

        {activeModule === 'chat' && (
          <>
            <button className="new-chat-button" type="button" onClick={startNewSession}>
              <MessageSquarePlus size={18} aria-hidden="true" />
              <span>新会话</span>
            </button>

            <div className="session-list">
              {sessions.length === 0 ? (
                <p className="empty-copy">暂无历史会话</p>
              ) : (
                sessions.map((session) => (
                  <button
                    className={session.id === activeSessionId ? 'session-item active' : 'session-item'}
                    key={session.id}
                    type="button"
                    onClick={() => setActiveSessionId(session.id)}
                  >
                    <span>{session.title}</span>
                    <small>{shortSession(session.id)}</small>
                  </button>
                ))
              )}
            </div>
          </>
        )}

        {activeModule === 'documents' && (
          <div className="module-summary">
            <strong>{documents.length}</strong>
            <span>已入库文档</span>
          </div>
        )}
      </aside>

      {activeModule === 'chat' ? (
        <>
          <section className="chat-panel" aria-label="聊天区">
            <header className="chat-header">
              <div>
                <span className="eyebrow">当前会话</span>
                <h2>{activeTitle}</h2>
              </div>
              <div className="status-pill">{activeSessionId ? shortSession(activeSessionId) : 'draft'}</div>
            </header>

            <div className="message-list">
              {messages.length === 0 ? (
                <div className="welcome-state">
                  <h3>上传资料后开始提问</h3>
                  <p>支持连续追问，回答会附带命中的知识库片段。</p>
                </div>
              ) : (
                messages.map((message, index) => (
                  <article className={`message ${message.role}`} key={`${message.createdAt}-${index}`}>
                    <span>{message.role === 'user' ? '你' : '助手'}</span>
                    <p>{message.content}</p>
                  </article>
                ))
              )}
              {isSending && (
                <article className="message assistant pending">
                  <span>助手</span>
                  <p><Loader2 className="spin" size={16} aria-hidden="true" /> 正在检索知识库并生成回答</p>
                </article>
              )}
            </div>

            {error && <div className="error-banner" role="alert">{error}</div>}

            <form className="composer" onSubmit={handleSubmit}>
              <label htmlFor="question">输入问题</label>
              <div className="composer-row">
                <textarea
                  id="question"
                  value={input}
                  onChange={(event) => setInput(event.target.value)}
                  placeholder="例如：这份文档的核心结论是什么？"
                  rows={3}
                />
                <button type="submit" disabled={!canSend} aria-label="发送问题">
                  {isSending ? <Loader2 className="spin" size={18} aria-hidden="true" /> : <Send size={18} aria-hidden="true" />}
                </button>
              </div>
            </form>
          </section>

          <aside className="knowledge-panel source-panel" aria-label="来源片段">
            <section className="source-list">
              <div className="panel-heading">
                <FileText size={18} aria-hidden="true" />
                <h2>来源片段</h2>
              </div>
              {sources.length === 0 ? (
                <p className="empty-copy">回答后会显示命中的片段</p>
              ) : (
                sources.map((source, index) => (
                  <article className="source-item" key={`${source.documentId}-${source.chunkId}-${index}`}>
                    <strong>{source.title}</strong>
                    {source.chunkIndex != null && <small>Chunk #{source.chunkIndex + 1}</small>}
                    <p>{source.snippet}</p>
                  </article>
                ))
              )}
            </section>
          </aside>
        </>
      ) : (
        <section className="document-module" aria-label="文档管理">
          <header className="document-header">
            <div>
              <span className="eyebrow">知识库</span>
              <h2>文档管理</h2>
            </div>
            <button className="refresh-button" type="button" onClick={() => loadDocuments()} disabled={isLoadingDocuments}>
              {isLoadingDocuments ? <Loader2 className="spin" size={16} aria-hidden="true" /> : <Layers size={16} aria-hidden="true" />}
              <span>刷新</span>
            </button>
          </header>

          {error && <div className="error-banner" role="alert">{error}</div>}

          <div className="document-workspace">
            <section className="document-library">
              <div className="upload-box">
                <div className="panel-heading">
                  <Upload size={18} aria-hidden="true" />
                  <h2>上传文档</h2>
                </div>
                <label className="upload-target">
                  <Upload size={22} aria-hidden="true" />
                  <span>{isUploading ? '解析中...' : '选择文档'}</span>
                  <input
                    type="file"
                    accept=".pdf,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.png,.jpg,.jpeg,.jp2,.webp,.gif,.bmp"
                    disabled={isUploading}
                    onChange={(event) => handleUpload(event.target.files?.[0])}
                  />
                </label>
                {uploadResult && (
                  <div className="upload-result">
                    <strong>{uploadResult.filename}</strong>
                    <span>{uploadResult.markdownFilename} 已切为 {uploadResult.chunks} 个片段</span>
                  </div>
                )}
              </div>

              <div className="document-browser">
                <div className="panel-heading">
                  <Layers size={18} aria-hidden="true" />
                  <h2>已上传文档</h2>
                </div>
                {isLoadingDocuments ? (
                  <p className="empty-copy">正在加载文档</p>
                ) : documents.length === 0 ? (
                  <p className="empty-copy">暂无已入库文档</p>
                ) : (
                  <div className="document-list">
                    {documents.map((document) => (
                      <button
                        className={document.documentId === selectedDocumentId ? 'document-item active' : 'document-item'}
                        key={document.documentId}
                        type="button"
                        onClick={() => loadDocumentChunks(document.documentId)}
                      >
                        <strong>{document.filename}</strong>
                        <span>{document.chunkCount} 个切块 · {shortSession(document.documentId)}</span>
                      </button>
                    ))}
                  </div>
                )}
              </div>
            </section>

            <section className="chunk-viewer">
              <div className="panel-heading">
                <FileText size={18} aria-hidden="true" />
                <h2>切块内容</h2>
              </div>
              {isLoadingChunks ? (
                <p className="empty-copy">正在加载切块</p>
              ) : !chunkDetail ? (
                <p className="empty-copy">选择左侧文档后查看完整切块内容</p>
              ) : (
                <>
                  <div className="chunk-document-meta">
                    <strong>{chunkDetail.document.filename}</strong>
                    <span>{chunkDetail.document.markdownFilename} · {chunkDetail.chunks.length} 个切块</span>
                  </div>
                  <div className="chunk-list">
                    {chunkDetail.chunks.map((chunk) => (
                      <article className="chunk-item" key={chunk.id}>
                        <header>
                          <strong>Chunk #{chunk.chunkIndex + 1}</strong>
                          <span>{chunk.charCount} 字符</span>
                        </header>
                        <small>{chunk.id}</small>
                        <pre>{chunk.content}</pre>
                      </article>
                    ))}
                  </div>
                </>
              )}
            </section>
          </div>
        </section>
      )}
    </main>
  );
}

function upsertSession(sessions: SessionSummary[], id: string, question: string): SessionSummary[] {
  const next: SessionSummary = {
    id,
    title: question.length > 22 ? `${question.slice(0, 22)}...` : question,
    updatedAt: nowIso()
  };
  return [next, ...sessions.filter((session) => session.id !== id)];
}
