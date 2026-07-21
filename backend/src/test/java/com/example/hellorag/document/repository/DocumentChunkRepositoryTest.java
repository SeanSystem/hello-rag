package com.example.hellorag.document.repository;

import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@Import(DocumentChunkRepository.class)
class DocumentChunkRepositoryTest {

    @Autowired
    private DocumentChunkRepository repository;

    @Test
    void savesAndReadsDocumentsWithChunks() {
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
        List<StoredParentDocumentChunk> parents = List.of(
                new StoredParentDocumentChunk("parent-1", "doc-1", 0, "Guide > Install", "Install", "# Guide\n\n## Install\n\nRun setup.", 31, 1),
                new StoredParentDocumentChunk("parent-2", "doc-1", 1, "Guide > Usage", "Usage", "# Guide\n\n## Usage\n\nAsk questions.", 34, 1)
        );
        List<StoredDocumentChunk> chunks = List.of(
                new StoredDocumentChunk("chunk-1", "doc-1", "parent-1", 0, 0, "Guide > Install", "Install", "# Guide\n\n## Install\n\nRun setup.", 31, null, null),
                new StoredDocumentChunk("chunk-2", "doc-1", "parent-2", 1, 0, "Guide > Usage", "Usage", "# Guide\n\n## Usage\n\nAsk questions.", 34, null, null)
        );

        repository.save(document, parents, chunks);

        assertThat(repository.findAllDocuments())
                .containsExactly(document);
        assertThat(repository.findParentChunksByDocumentId("doc-1"))
                .containsExactlyElementsOf(parents);
        assertThat(repository.findChunksByDocumentId("doc-1"))
                .containsExactlyElementsOf(chunks);
        assertThat(repository.findDocumentById("missing")).isEmpty();
    }
}
