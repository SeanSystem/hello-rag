package com.example.hellorag.document.application;

import com.example.hellorag.document.api.ReindexResponse;
import com.example.hellorag.document.application.DocumentReindexService;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentReindexServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void rebuildsVectorStoreFromPersistedChunks() {
        VectorStore vectorStore = mock(VectorStore.class);
        DocumentChunkRepository repository = mock(DocumentChunkRepository.class);
        DocumentReindexService service = new DocumentReindexService(vectorStore, repository);
        StoredDocument document = new StoredDocument(
                "doc-1",
                "guide.pdf",
                "guide.md",
                "task-1",
                "https://cdn.example/full.md",
                "# raw",
                "# cleaned",
                2,
                0,
                0,
                "SKIPPED",
                Instant.parse("2026-06-18T09:00:00Z")
        );
        when(repository.findAllDocuments()).thenReturn(List.of(document));
        when(repository.findParentChunksByDocumentId("doc-1")).thenReturn(List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide", "Guide", "# Guide", 7, 1),
                new StoredParentDocumentChunk("parent-2", "doc-1", 1, "Guide > Usage", "Usage", "## Usage", 8, 1)
        ));
        when(repository.findChunksByDocumentId("doc-1")).thenReturn(List.of(
                new StoredDocumentChunk("chunk-1", "doc-1", "parent-1", 0, 0, "Guide", "Guide", "# Guide", 7, null, null),
                new StoredDocumentChunk("chunk-2", "doc-1", "parent-2", 1, 0, "Guide > Usage", "Usage", "## Usage", 8, null, null)
        ));

        ReindexResponse response = service.reindexAll();

        assertThat(response.documents()).isEqualTo(1);
        assertThat(response.chunks()).isEqualTo(2);
        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(captor.getValue())
                .extracting(Document::getText)
                .containsExactly("# Guide", "## Usage");
        assertThat(captor.getValue())
                .allSatisfy(vectorDocument -> assertThat(vectorDocument.getMetadata())
                        .containsEntry("documentId", "doc-1")
                        .containsKeys("parentId", "parentIndex", "chunkId", "chunkIndex", "childIndex", "title", "headingPath", "markdownUrl"));
    }
}
