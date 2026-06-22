import { FormEvent, KeyboardEvent, ReactNode, useEffect, useMemo, useState } from 'react';
import { FileText, Layers, Loader2, MessageSquarePlus, MessagesSquare, Send, Upload } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import remarkGfm from 'remark-gfm';
import { fetchConversation, fetchConversations, fetchDocumentChunks, fetchDocuments, streamChatMessage, uploadDocument } from './api';
import type { ChatMessage, ChatSession, DocumentChunksResponse, SourceSnippet, StoredDocument, UploadResponse } from './types';

type ActiveModule = 'chat' | 'documents';

function nowIso() {
  return new Date().toISOString();
}

function shortSession(sessionId: string) {
  return sessionId.slice(0, 8);
}

function markdownWithSourceLinks(content: string) {
  return content.replace(/(?:【\s*Source\s*(\d+)\s*】|\[\s*Source\s*(\d+)\s*\])/gi, (_, bracketNumber, squareNumber) => {
    const sourceNumber = bracketNumber ?? squareNumber;
    return `[Source ${sourceNumber}](#source-${Number.parseInt(sourceNumber, 10) - 1})`;
  });
}

function latestAssistantMessageIndex(messages: ChatMessage[]) {
  for (let index = messages.length - 1; index >= 0; index -= 1) {
    if (messages[index].role === 'assistant' && (messages[index].sources?.length ?? 0) > 0) {
      return index;
    }
  }
  return null;
}

function findLatestAssistantIndex(messages: ChatMessage[]) {
  for (let index = messages.length - 1; index >= 0; index -= 1) {
    if (messages[index].role === 'assistant') {
      return index;
    }
  }
  return null;
}

export default function App() {
  const [activeModule, setActiveModule] = useState<ActiveModule>('chat');
  const [sessions, setSessions] = useState<ChatSession[]>([]);
  const [activeSessionId, setActiveSessionId] = useState<string | undefined>();
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [activeAssistantMessageIndex, setActiveAssistantMessageIndex] = useState<number | null>(null);
  const [selectedSourceIndex, setSelectedSourceIndex] = useState<number | null>(null);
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
    return sessions.find((session) => session.sessionId === activeSessionId)?.title ?? `会话 ${shortSession(activeSessionId)}`;
  }, [activeSessionId, sessions]);

  const activeSources = useMemo(() => {
    if (activeAssistantMessageIndex == null) {
      return [];
    }
    const message = messages[activeAssistantMessageIndex];
    return message?.role === 'assistant' ? message.sources ?? [] : [];
  }, [activeAssistantMessageIndex, messages]);

  const visibleSources = useMemo(() => {
    if (selectedSourceIndex == null) {
      return activeSources.map((source, index) => ({ source, index }));
    }
    const selectedSource = activeSources[selectedSourceIndex];
    return selectedSource ? [{ source: selectedSource, index: selectedSourceIndex }] : [];
  }, [activeSources, selectedSourceIndex]);

  const isWaitingForAssistantMessage = isSending && messages[messages.length - 1]?.role !== 'assistant';

  useEffect(() => {
    void loadDocuments();
    void loadConversations();
  }, []);

  async function loadConversations() {
    try {
      const response = await fetchConversations();
      setSessions(response);
    } catch (err) {
      setError(err instanceof Error ? err.message : '会话列表加载失败');
    }
  }

  async function loadConversation(sessionId: string) {
    setActiveSessionId(sessionId);
    setActiveAssistantMessageIndex(null);
    setSelectedSourceIndex(null);
    setError(null);
    try {
      const response = await fetchConversation(sessionId);
      setMessages(response);
      setActiveAssistantMessageIndex(latestAssistantMessageIndex(response));
    } catch (err) {
      setError(err instanceof Error ? err.message : '会话历史加载失败');
    }
  }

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
      createdAt: nowIso(),
      sources: []
    };
    setMessages((current) => [...current, optimisticUserMessage]);

    try {
      await streamChatMessage({
        sessionId: activeSessionId,
        message: question
      }, {
        onMetadata(metadata) {
          setActiveSessionId(metadata.sessionId);
          setMessages((current) => {
            if (current[current.length - 1]?.role === 'assistant') {
              const next = [...current];
              next[next.length - 1] = {
                ...next[next.length - 1],
                sources: metadata.sources
              };
              setActiveAssistantMessageIndex(next.length - 1);
              return next;
            }
            const next = [
              ...current,
              {
                role: 'assistant',
                content: '',
                createdAt: nowIso(),
                sources: metadata.sources
              } satisfies ChatMessage
            ];
            setActiveAssistantMessageIndex(next.length - 1);
            return next;
          });
          setSelectedSourceIndex(null);
        },
        onDelta(delta) {
          setMessages((current) => {
            const assistantIndex = findLatestAssistantIndex(current);
            if (assistantIndex == null) {
              return [
                ...current,
                {
                  role: 'assistant',
                  content: delta.content,
                  createdAt: nowIso(),
                  sources: []
                }
              ];
            }
            const next = [...current];
            next[assistantIndex] = {
              ...next[assistantIndex],
              content: `${next[assistantIndex].content}${delta.content}`
            };
            setActiveAssistantMessageIndex(assistantIndex);
            return next;
          });
        },
        onDone(done) {
          setActiveSessionId(done.sessionId);
        }
      });
      await loadConversations();
    } catch (err) {
      setError(err instanceof Error ? err.message : '发送失败');
    } finally {
      setIsSending(false);
    }
  }

  function handleQuestionKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key !== 'Enter' || event.shiftKey || event.nativeEvent.isComposing) {
      return;
    }
    event.preventDefault();
    if (canSend) {
      event.currentTarget.form?.requestSubmit();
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
    setActiveAssistantMessageIndex(null);
    setSelectedSourceIndex(null);
    setError(null);
  }

  function selectSource(messageIndex: number, index: number) {
    const messageSources = messages[messageIndex]?.sources ?? [];
    if (index >= 0 && index < messageSources.length) {
      setActiveAssistantMessageIndex(messageIndex);
      setSelectedSourceIndex(index);
    }
  }

  function renderAssistantAnswer(content: string, messageSources: SourceSnippet[], messageIndex: number): ReactNode {
    return (
      <div className="markdown-content">
        <ReactMarkdown
          remarkPlugins={[remarkGfm]}
          components={{
            a({ children, href }) {
              if (href?.startsWith('#source-')) {
                const sourceIndex = Number.parseInt(href.slice('#source-'.length), 10);
                return (
                  <button
                    className={messageIndex === activeAssistantMessageIndex && sourceIndex === selectedSourceIndex ? 'source-reference active' : 'source-reference'}
                    disabled={Number.isNaN(sourceIndex) || sourceIndex < 0 || sourceIndex >= messageSources.length}
                    type="button"
                    onClick={() => selectSource(messageIndex, sourceIndex)}
                  >
                    {children}
                  </button>
                );
              }
              return (
                <a href={href} target="_blank" rel="noreferrer">
                  {children}
                </a>
              );
            }
          }}
        >
          {markdownWithSourceLinks(content)}
        </ReactMarkdown>
      </div>
    );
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
                    className={session.sessionId === activeSessionId ? 'session-item active' : 'session-item'}
                    key={session.sessionId}
                    type="button"
                    onClick={() => loadConversation(session.sessionId)}
                  >
                    <span>{session.title}</span>
                    <small>{shortSession(session.sessionId)}</small>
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
                    {message.role === 'assistant' ? renderAssistantAnswer(message.content, message.sources ?? [], index) : <p>{message.content}</p>}
                  </article>
                ))
              )}
              {isWaitingForAssistantMessage && (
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
                  onKeyDown={handleQuestionKeyDown}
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
                <h2>{selectedSourceIndex == null ? '来源片段' : `Source ${selectedSourceIndex + 1}`}</h2>
              </div>
              {activeSources.length === 0 ? (
                <p className="empty-copy">回答后会显示命中的片段</p>
              ) : selectedSourceIndex != null && visibleSources.length === 0 ? (
                <p className="empty-copy">这个引用没有对应片段</p>
              ) : (
                <>
                  {selectedSourceIndex != null && (
                    <button className="show-all-sources" type="button" onClick={() => setSelectedSourceIndex(null)}>
                      显示全部来源
                    </button>
                  )}
                  {visibleSources.map(({ source, index }) => (
                    <article
                      className={index === selectedSourceIndex ? 'source-item active' : 'source-item'}
                      key={`${source.documentId}-${source.chunkId}-${index}`}
                    >
                      <span className="source-label">Source {index + 1}</span>
                      <strong>{source.title}</strong>
                      {source.chunkIndex != null && <small>Chunk #{source.chunkIndex + 1}</small>}
                      <p>{source.snippet}</p>
                    </article>
                  ))}
                </>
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
