package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentIngestionServiceTest {

    @Test
    @SuppressWarnings("unchecked")
    void convertsUploadedFileToMarkdownWithMineruBeforeStoringChunks() throws Exception {
        VectorStore vectorStore = mock(VectorStore.class);
        MineruMarkdownClient mineruClient = mock(MineruMarkdownClient.class);
        DocumentChunkRepository repository = mock(DocumentChunkRepository.class);
        ApplicationProperties properties = new ApplicationProperties(4, 12, 120, 20, null);
        DocumentIngestionService service = new DocumentIngestionService(
                vectorStore,
                mineruClient,
                new MarkdownChunker(properties.chunkSize(), properties.chunkOverlap()),
                repository
        );
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "guide.pdf",
                "application/pdf",
                "fake-pdf".getBytes()
        );
        when(mineruClient.parse(file)).thenReturn(new MineruMarkdownResult(
                "task-123",
                "https://cdn.example/full.md",
                "# Guide\n\n## Install\n\nRun setup.\n\n## Usage\n\nAsk questions."
        ));

        UploadResponse response = service.ingest(file);

        assertThat(response.filename()).isEqualTo("guide.pdf");
        assertThat(response.markdownFilename()).isEqualTo("guide.md");
        assertThat(response.mineruTaskId()).isEqualTo("task-123");
        assertThat(response.chunks()).isEqualTo(3);
        verify(mineruClient).parse(file);

        ArgumentCaptor<List<Document>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(captor.capture());
        assertThat(captor.getValue())
                .extracting(Document::getText)
                .containsExactly(
                        "# Guide",
                        "## Install\n\nRun setup.",
                        "## Usage\n\nAsk questions."
                );
        assertThat(captor.getValue())
                .allSatisfy(document -> {
                    assertThat(document.getMetadata()).containsKeys("documentId", "chunkId", "chunkIndex");
                    assertThat(document.getMetadata().get("documentId")).isEqualTo(response.documentId());
                });

        ArgumentCaptor<StoredDocument> documentCaptor = ArgumentCaptor.forClass(StoredDocument.class);
        ArgumentCaptor<List<StoredDocumentChunk>> chunksCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).save(documentCaptor.capture(), chunksCaptor.capture());
        assertThat(documentCaptor.getValue().documentId()).isEqualTo(response.documentId());
        assertThat(chunksCaptor.getValue()).hasSize(3);
        for (int i = 0; i < chunksCaptor.getValue().size(); i++) {
            StoredDocumentChunk storedChunk = chunksCaptor.getValue().get(i);
            Document vectorChunk = captor.getValue().get(i);
            assertThat(storedChunk.documentId()).isEqualTo(response.documentId());
            assertThat(storedChunk.chunkIndex()).isEqualTo(i);
            assertThat(storedChunk.id()).isEqualTo(vectorChunk.getMetadata().get("chunkId"));
            assertThat(vectorChunk.getMetadata().get("chunkIndex")).isEqualTo(i);
        }
    }
}
