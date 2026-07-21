package com.example.hellorag.document.repository;

import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredDocumentImage;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class DocumentChunkRepository {

    private final JdbcClient jdbcClient;

    public DocumentChunkRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Transactional
    public void save(
            StoredDocument document,
            List<StoredParentDocumentChunk> parentChunks,
            List<StoredDocumentChunk> chunks
    ) {
        save(document, parentChunks, chunks, List.of());
    }

    @Transactional
    public void save(
            StoredDocument document,
            List<StoredParentDocumentChunk> parentChunks,
            List<StoredDocumentChunk> chunks,
            List<StoredDocumentImage> images
    ) {
        jdbcClient.sql("""
                        INSERT INTO rag_documents (
                            document_id, filename, markdown_filename, mineru_task_id,
                            markdown_url, raw_markdown, cleaned_markdown, chunk_count,
                            image_count, useful_image_count, image_processing_status, created_at
                        )
                        VALUES (:documentId, :filename, :markdownFilename, :mineruTaskId,
                            :markdownUrl, :rawMarkdown, :cleanedMarkdown, :chunkCount,
                            :imageCount, :usefulImageCount, :imageProcessingStatus, :createdAt)
                        """)
                .param("documentId", document.documentId())
                .param("filename", document.filename())
                .param("markdownFilename", document.markdownFilename())
                .param("mineruTaskId", document.mineruTaskId())
                .param("markdownUrl", document.markdownUrl())
                .param("rawMarkdown", document.rawMarkdown())
                .param("cleanedMarkdown", document.cleanedMarkdown())
                .param("chunkCount", document.chunkCount())
                .param("imageCount", document.imageCount())
                .param("usefulImageCount", document.usefulImageCount())
                .param("imageProcessingStatus", document.imageProcessingStatus())
                .param("createdAt", Timestamp.from(document.createdAt()))
                .update();

        for (StoredParentDocumentChunk parentChunk : parentChunks) {
            jdbcClient.sql("""
                            INSERT INTO rag_document_parent_chunks (
                                id, document_id, parent_index, heading_path, title, content, char_count, child_count
                            )
                            VALUES (:id, :documentId, :parentIndex, :headingPath, :title, :content, :charCount, :childCount)
                            """)
                    .param("id", parentChunk.id())
                    .param("documentId", parentChunk.documentId())
                    .param("parentIndex", parentChunk.parentIndex())
                    .param("headingPath", parentChunk.headingPath())
                    .param("title", parentChunk.title())
                    .param("content", parentChunk.content())
                    .param("charCount", parentChunk.charCount())
                    .param("childCount", parentChunk.childCount())
                    .update();
        }

        for (StoredDocumentChunk chunk : chunks) {
            jdbcClient.sql("""
                            INSERT INTO rag_document_chunks (
                                id, document_id, parent_id, chunk_index, child_index, heading_path, title,
                                content, char_count, start_offset, end_offset
                            )
                            VALUES (:id, :documentId, :parentId, :chunkIndex, :childIndex, :headingPath, :title,
                                :content, :charCount, :startOffset, :endOffset)
                            """)
                    .param("id", chunk.id())
                    .param("documentId", chunk.documentId())
                    .param("parentId", chunk.parentId())
                    .param("chunkIndex", chunk.chunkIndex())
                    .param("childIndex", chunk.childIndex())
                    .param("headingPath", chunk.headingPath())
                    .param("title", chunk.title())
                    .param("content", chunk.content())
                    .param("charCount", chunk.charCount())
                    .param("startOffset", chunk.startOffset())
                    .param("endOffset", chunk.endOffset())
                    .update();
        }

        for (StoredDocumentImage image : images) {
            jdbcClient.sql("""
                            INSERT INTO rag_document_images (
                                id, document_id, image_index, section_heading_path, section_title, markdown_image_text,
                                image_path, alt_text, surrounding_text, candidate_score, selected, image_type,
                                ocr_text, image_summary, importance_reason, processing_status, created_at
                            )
                            VALUES (:id, :documentId, :imageIndex, :sectionHeadingPath, :sectionTitle, :markdownImageText,
                                :imagePath, :altText, :surroundingText, :candidateScore, :selected, :imageType,
                                :ocrText, :imageSummary, :importanceReason, :processingStatus, :createdAt)
                            """)
                    .param("id", image.id())
                    .param("documentId", image.documentId())
                    .param("imageIndex", image.imageIndex())
                    .param("sectionHeadingPath", image.sectionHeadingPath())
                    .param("sectionTitle", image.sectionTitle())
                    .param("markdownImageText", image.markdownImageText())
                    .param("imagePath", image.imagePath())
                    .param("altText", image.altText())
                    .param("surroundingText", image.surroundingText())
                    .param("candidateScore", image.candidateScore())
                    .param("selected", image.selected())
                    .param("imageType", image.imageType())
                    .param("ocrText", image.ocrText())
                    .param("imageSummary", image.imageSummary())
                    .param("importanceReason", image.importanceReason())
                    .param("processingStatus", image.processingStatus())
                    .param("createdAt", Timestamp.from(image.createdAt()))
                    .update();
        }
    }

    public List<StoredDocument> findAllDocuments() {
        return jdbcClient.sql("""
                        SELECT document_id, filename, markdown_filename, mineru_task_id,
                               markdown_url, raw_markdown, cleaned_markdown, chunk_count,
                               image_count, useful_image_count, image_processing_status, created_at
                        FROM rag_documents
                        ORDER BY created_at DESC
                        """)
                .query((rs, rowNum) -> new StoredDocument(
                        rs.getString("document_id"),
                        rs.getString("filename"),
                        rs.getString("markdown_filename"),
                        rs.getString("mineru_task_id"),
                        rs.getString("markdown_url"),
                        rs.getString("raw_markdown"),
                        rs.getString("cleaned_markdown"),
                        rs.getInt("chunk_count"),
                        rs.getInt("image_count"),
                        rs.getInt("useful_image_count"),
                        rs.getString("image_processing_status"),
                        toInstant(rs.getTimestamp("created_at"))
                ))
                .list();
    }

    public Optional<StoredDocument> findDocumentById(String documentId) {
        return jdbcClient.sql("""
                        SELECT document_id, filename, markdown_filename, mineru_task_id,
                               markdown_url, raw_markdown, cleaned_markdown, chunk_count,
                               image_count, useful_image_count, image_processing_status, created_at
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
                        rs.getString("raw_markdown"),
                        rs.getString("cleaned_markdown"),
                        rs.getInt("chunk_count"),
                        rs.getInt("image_count"),
                        rs.getInt("useful_image_count"),
                        rs.getString("image_processing_status"),
                        toInstant(rs.getTimestamp("created_at"))
                ))
                .optional();
    }

    public List<StoredDocumentImage> findImagesByDocumentId(String documentId) {
        return jdbcClient.sql("""
                        SELECT id, document_id, image_index, section_heading_path, section_title, markdown_image_text,
                               image_path, alt_text, surrounding_text, candidate_score, selected, image_type,
                               ocr_text, image_summary, importance_reason, processing_status, created_at
                        FROM rag_document_images
                        WHERE document_id = :documentId
                        ORDER BY image_index ASC
                        """)
                .param("documentId", documentId)
                .query((rs, rowNum) -> new StoredDocumentImage(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getInt("image_index"),
                        rs.getString("section_heading_path"),
                        rs.getString("section_title"),
                        rs.getString("markdown_image_text"),
                        rs.getString("image_path"),
                        rs.getString("alt_text"),
                        rs.getString("surrounding_text"),
                        rs.getDouble("candidate_score"),
                        rs.getBoolean("selected"),
                        rs.getString("image_type"),
                        rs.getString("ocr_text"),
                        rs.getString("image_summary"),
                        rs.getString("importance_reason"),
                        rs.getString("processing_status"),
                        toInstant(rs.getTimestamp("created_at"))
                ))
                .list();
    }

    public List<StoredDocumentChunk> findChunksByDocumentId(String documentId) {
        return jdbcClient.sql("""
                        SELECT id, document_id, parent_id, chunk_index, child_index, heading_path, title,
                               content, char_count, start_offset, end_offset
                        FROM rag_document_chunks
                        WHERE document_id = :documentId
                        ORDER BY chunk_index ASC
                        """)
                .param("documentId", documentId)
                .query((rs, rowNum) -> new StoredDocumentChunk(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getString("parent_id"),
                        rs.getInt("chunk_index"),
                        rs.getInt("child_index"),
                        rs.getString("heading_path"),
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getInt("char_count"),
                        (Integer) rs.getObject("start_offset"),
                        (Integer) rs.getObject("end_offset")
                ))
                .list();
    }

    public List<StoredDocumentChunk> findAllChunks() {
        return jdbcClient.sql("""
                        SELECT id, document_id, parent_id, chunk_index, child_index, heading_path, title,
                               content, char_count, start_offset, end_offset
                        FROM rag_document_chunks
                        ORDER BY chunk_index ASC
                        """)
                .query((rs, rowNum) -> new StoredDocumentChunk(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getString("parent_id"),
                        rs.getInt("chunk_index"),
                        rs.getInt("child_index"),
                        rs.getString("heading_path"),
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getInt("char_count"),
                        (Integer) rs.getObject("start_offset"),
                        (Integer) rs.getObject("end_offset")
                ))
                .list();
    }

    public List<StoredParentDocumentChunk> findParentChunksByDocumentId(String documentId) {
        return jdbcClient.sql("""
                        SELECT id, document_id, parent_index, heading_path, title, content, char_count, child_count
                        FROM rag_document_parent_chunks
                        WHERE document_id = :documentId
                        ORDER BY parent_index ASC
                        """)
                .param("documentId", documentId)
                .query((rs, rowNum) -> new StoredParentDocumentChunk(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getInt("parent_index"),
                        rs.getString("heading_path"),
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getInt("char_count"),
                        rs.getInt("child_count")
                ))
                .list();
    }

    public List<StoredParentDocumentChunk> findParentChunksByIds(List<String> parentIds) {
        if (parentIds == null || parentIds.isEmpty()) {
            return List.of();
        }

        List<StoredParentDocumentChunk> parents = new ArrayList<>();
        for (String parentId : parentIds) {
            jdbcClient.sql("""
                            SELECT id, document_id, parent_index, heading_path, title, content, char_count, child_count
                            FROM rag_document_parent_chunks
                            WHERE id = :parentId
                            """)
                    .param("parentId", parentId)
                    .query((rs, rowNum) -> new StoredParentDocumentChunk(
                            rs.getString("id"),
                            rs.getString("document_id"),
                            rs.getInt("parent_index"),
                            rs.getString("heading_path"),
                            rs.getString("title"),
                            rs.getString("content"),
                            rs.getInt("char_count"),
                            rs.getInt("child_count")
                    ))
                    .optional()
                    .ifPresent(parents::add);
        }
        return parents;
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp.toInstant();
    }
}
