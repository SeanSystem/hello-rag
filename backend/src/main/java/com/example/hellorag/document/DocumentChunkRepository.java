package com.example.hellorag.document;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class DocumentChunkRepository {

    private final JdbcClient jdbcClient;

    public DocumentChunkRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional
    public void save(StoredDocument document, List<StoredDocumentChunk> chunks) {
        jdbcClient.sql("""
                        INSERT INTO rag_documents (
                            document_id, filename, markdown_filename, mineru_task_id,
                            markdown_url, chunk_count, created_at
                        )
                        VALUES (:documentId, :filename, :markdownFilename, :mineruTaskId,
                            :markdownUrl, :chunkCount, :createdAt)
                        """)
                .param("documentId", document.documentId())
                .param("filename", document.filename())
                .param("markdownFilename", document.markdownFilename())
                .param("mineruTaskId", document.mineruTaskId())
                .param("markdownUrl", document.markdownUrl())
                .param("chunkCount", document.chunkCount())
                .param("createdAt", Timestamp.from(document.createdAt()))
                .update();

        for (StoredDocumentChunk chunk : chunks) {
            jdbcClient.sql("""
                            INSERT INTO rag_document_chunks (
                                id, document_id, chunk_index, content, char_count
                            )
                            VALUES (:id, :documentId, :chunkIndex, :content, :charCount)
                            """)
                    .param("id", chunk.id())
                    .param("documentId", chunk.documentId())
                    .param("chunkIndex", chunk.chunkIndex())
                    .param("content", chunk.content())
                    .param("charCount", chunk.charCount())
                    .update();
        }
    }

    public List<StoredDocument> findAllDocuments() {
        return jdbcClient.sql("""
                        SELECT document_id, filename, markdown_filename, mineru_task_id,
                               markdown_url, chunk_count, created_at
                        FROM rag_documents
                        ORDER BY created_at DESC
                        """)
                .query((rs, rowNum) -> new StoredDocument(
                        rs.getString("document_id"),
                        rs.getString("filename"),
                        rs.getString("markdown_filename"),
                        rs.getString("mineru_task_id"),
                        rs.getString("markdown_url"),
                        rs.getInt("chunk_count"),
                        toInstant(rs.getTimestamp("created_at"))
                ))
                .list();
    }

    public Optional<StoredDocument> findDocumentById(String documentId) {
        return jdbcClient.sql("""
                        SELECT document_id, filename, markdown_filename, mineru_task_id,
                               markdown_url, chunk_count, created_at
                        FROM rag_documents
                        WHERE document_id = :documentId
                        """)
                .param("documentId", documentId)
                .query((rs, rowNum) -> new StoredDocument(
                        rs.getString("document_id"),
                        rs.getString("filename"),
                        rs.getString("markdown_filename"),
                        rs.getString("mineru_task_id"),
                        rs.getString("markdown_url"),
                        rs.getInt("chunk_count"),
                        toInstant(rs.getTimestamp("created_at"))
                ))
                .optional();
    }

    public List<StoredDocumentChunk> findChunksByDocumentId(String documentId) {
        return jdbcClient.sql("""
                        SELECT id, document_id, chunk_index, content, char_count
                        FROM rag_document_chunks
                        WHERE document_id = :documentId
                        ORDER BY chunk_index ASC
                        """)
                .param("documentId", documentId)
                .query((rs, rowNum) -> new StoredDocumentChunk(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getInt("chunk_index"),
                        rs.getString("content"),
                        rs.getInt("char_count")
                ))
                .list();
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp.toInstant();
    }
}
