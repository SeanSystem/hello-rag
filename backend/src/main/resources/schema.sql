CREATE TABLE IF NOT EXISTS rag_documents (
    document_id VARCHAR(64) PRIMARY KEY,
    filename VARCHAR(512) NOT NULL,
    markdown_filename VARCHAR(512) NOT NULL,
    mineru_task_id VARCHAR(128) NOT NULL,
    markdown_url VARCHAR(2048) NOT NULL,
    chunk_count INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS rag_document_chunks (
    id VARCHAR(64) PRIMARY KEY,
    document_id VARCHAR(64) NOT NULL,
    chunk_index INTEGER NOT NULL,
    content CLOB NOT NULL,
    char_count INTEGER NOT NULL,
    CONSTRAINT fk_rag_document_chunks_document
        FOREIGN KEY (document_id)
        REFERENCES rag_documents (document_id)
        ON DELETE CASCADE,
    CONSTRAINT uq_rag_document_chunks_document_index
        UNIQUE (document_id, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_rag_document_chunks_document_id
    ON rag_document_chunks (document_id);

CREATE INDEX IF NOT EXISTS idx_rag_documents_created_at
    ON rag_documents (created_at);
