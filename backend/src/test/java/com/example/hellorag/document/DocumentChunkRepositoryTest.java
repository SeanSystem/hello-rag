package com.example.hellorag.document;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;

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
                2,
                Instant.parse("2026-06-18T09:00:00Z")
        );
        List<StoredDocumentChunk> chunks = List.of(
                new StoredDocumentChunk("chunk-1", "doc-1", 0, "# Guide", 7),
                new StoredDocumentChunk("chunk-2", "doc-1", 1, "## Usage\n\nAsk questions.", 23)
        );

        repository.save(document, chunks);

        assertThat(repository.findAllDocuments())
                .containsExactly(document);
        assertThat(repository.findChunksByDocumentId("doc-1"))
                .containsExactlyElementsOf(chunks);
        assertThat(repository.findDocumentById("missing")).isEmpty();
    }
}
