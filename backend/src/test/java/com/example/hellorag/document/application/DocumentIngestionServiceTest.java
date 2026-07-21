package com.example.hellorag.document.application;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.api.UploadResponse;
import com.example.hellorag.document.application.DocumentIngestionService;
import com.example.hellorag.document.chunking.MarkdownChunker;
import com.example.hellorag.document.domain.StoredDocument;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import com.example.hellorag.document.domain.StoredDocumentImage;
import com.example.hellorag.document.domain.StoredParentDocumentChunk;
import com.example.hellorag.document.image.DocumentImageUnderstandingService;
import com.example.hellorag.document.image.ImageUnderstandingRequest;
import com.example.hellorag.document.image.ImageUnderstandingResult;
import com.example.hellorag.document.image.MarkdownImageSelector;
import com.example.hellorag.document.integration.mineru.MineruMarkdownClient;
import com.example.hellorag.document.integration.mineru.MineruMarkdownResult;
import com.example.hellorag.document.markdown.MarkdownImageEnricher;
import com.example.hellorag.document.markdown.MarkdownImageExtractor;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
        DocumentImageUnderstandingService imageUnderstandingService = mock(DocumentImageUnderstandingService.class);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(180, 90, 20),
                null,
                null,
                null,
                new ApplicationProperties.ImageProcessingProperties(
                        true,
                        0.6d,
                        20,
                        5,
                        true,
                        true,
                        3,
                        "https://api.siliconflow.cn/v1",
                        "sf-key",
                        "deepseek-ai/DeepSeek-OCR",
                        "Extract visible text and summarize the image for retrieval."
                )
        );
        DocumentIngestionService service = new DocumentIngestionService(
                vectorStore,
                mineruClient,
                new MarkdownChunker(
                        properties.chunking().parentChunkSize(),
                        properties.chunking().childChunkSize(),
                        properties.chunking().childChunkOverlap()
                ),
                repository,
                new MarkdownImageExtractor(),
                new MarkdownImageSelector(properties),
                new MarkdownImageEnricher(),
                imageUnderstandingService,
                properties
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
                "# Guide\n\n## Install\n\nRun setup.\n\n![架构图](images/arch.png)\n\n## Usage\n\nAsk questions.",
                java.util.Map.of("images/arch.png", "fake-image".getBytes())
        ));
        when(imageUnderstandingService.understand(org.mockito.ArgumentMatchers.any())).thenReturn(
                new ImageUnderstandingResult("architecture-diagram", "Milvus / Rerank", "该图描述了检索链路。", 0.9d, "siliconflow")
        );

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
                .hasSize(3);
        assertThat(captor.getValue())
                .anySatisfy(document -> assertThat(document.getText()).contains("[Image Insight]"));
        assertThat(captor.getValue())
                .anySatisfy(document -> assertThat(document.getText()).contains("Type: architecture-diagram"));
        assertThat(captor.getValue())
                .allSatisfy(document -> {
                    assertThat(document.getMetadata()).containsKeys("documentId", "chunkId", "chunkIndex", "parentId", "parentIndex", "childIndex");
                    assertThat(document.getMetadata().get("documentId")).isEqualTo(response.documentId());
                });

        ArgumentCaptor<StoredDocument> documentCaptor = ArgumentCaptor.forClass(StoredDocument.class);
        ArgumentCaptor<List<StoredParentDocumentChunk>> parentCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<StoredDocumentChunk>> chunksCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<StoredDocumentImage>> imagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).save(documentCaptor.capture(), parentCaptor.capture(), chunksCaptor.capture(), imagesCaptor.capture());
        assertThat(documentCaptor.getValue().documentId()).isEqualTo(response.documentId());
        assertThat(documentCaptor.getValue().rawMarkdown()).contains("![架构图](images/arch.png)");
        assertThat(documentCaptor.getValue().cleanedMarkdown()).contains("[Image Insight]");
        assertThat(documentCaptor.getValue().imageCount()).isEqualTo(1);
        assertThat(documentCaptor.getValue().usefulImageCount()).isEqualTo(1);
        assertThat(parentCaptor.getValue()).hasSize(1);
        assertThat(chunksCaptor.getValue()).hasSize(3);
        assertThat(imagesCaptor.getValue()).hasSize(1);
        assertThat(imagesCaptor.getValue().get(0).imageSummary()).isEqualTo("该图描述了检索链路。");
        for (int i = 0; i < chunksCaptor.getValue().size(); i++) {
            StoredDocumentChunk storedChunk = chunksCaptor.getValue().get(i);
            Document vectorChunk = captor.getValue().get(i);
            assertThat(storedChunk.documentId()).isEqualTo(response.documentId());
            assertThat(storedChunk.chunkIndex()).isEqualTo(i);
            assertThat(storedChunk.id()).isEqualTo(vectorChunk.getMetadata().get("chunkId"));
            assertThat(storedChunk.parentId()).isEqualTo(vectorChunk.getMetadata().get("parentId"));
            assertThat(vectorChunk.getMetadata().get("chunkIndex")).isEqualTo(i);
        }
    }

    @Test
    void processesSelectedImagesConcurrentlyWithinConfiguredLimit() throws Exception {
        VectorStore vectorStore = mock(VectorStore.class);
        MineruMarkdownClient mineruClient = mock(MineruMarkdownClient.class);
        DocumentChunkRepository repository = mock(DocumentChunkRepository.class);
        DocumentImageUnderstandingService imageUnderstandingService = mock(DocumentImageUnderstandingService.class);
        ApplicationProperties properties = new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(220, 120, 20),
                null,
                null,
                null,
                new ApplicationProperties.ImageProcessingProperties(
                        true,
                        0.6d,
                        20,
                        5,
                        true,
                        true,
                        2,
                        "https://api.siliconflow.cn/v1",
                        "sf-key",
                        "deepseek-ai/DeepSeek-OCR",
                        "Extract visible text and summarize the image for retrieval."
                )
        );
        DocumentIngestionService service = new DocumentIngestionService(
                vectorStore,
                mineruClient,
                new MarkdownChunker(
                        properties.chunking().parentChunkSize(),
                        properties.chunking().childChunkSize(),
                        properties.chunking().childChunkOverlap()
                ),
                repository,
                new MarkdownImageExtractor(),
                new MarkdownImageSelector(properties),
                new MarkdownImageEnricher(),
                imageUnderstandingService,
                properties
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
                "# Guide\n\n## Install\n\n![架构图](images/arch.png)\n\n## Usage\n\n![报错截图](images/error.png)",
                Map.of(
                        "images/arch.png", "fake-image-1".getBytes(),
                        "images/error.png", "fake-image-2".getBytes()
                )
        ));

        CountDownLatch started = new CountDownLatch(2);
        AtomicInteger currentConcurrency = new AtomicInteger();
        AtomicInteger maxConcurrency = new AtomicInteger();
        when(imageUnderstandingService.understand(any())).thenAnswer(invocation -> {
            int inFlight = currentConcurrency.incrementAndGet();
            maxConcurrency.updateAndGet(existing -> Math.max(existing, inFlight));
            started.countDown();
            try {
                started.await(1, TimeUnit.SECONDS);
                Thread.sleep(100);
            } finally {
                currentConcurrency.decrementAndGet();
            }
            ImageUnderstandingRequest request = invocation.getArgument(0);
            return new ImageUnderstandingResult("screenshot", request.imagePath(), "summary", 0.9d, "siliconflow");
        });

        UploadResponse response = service.ingest(file);

        assertThat(response.filename()).isEqualTo("guide.pdf");
        assertThat(maxConcurrency.get()).isGreaterThanOrEqualTo(2);

        ArgumentCaptor<StoredDocument> documentCaptor = ArgumentCaptor.forClass(StoredDocument.class);
        ArgumentCaptor<List<StoredParentDocumentChunk>> parentCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<StoredDocumentChunk>> chunksCaptor = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<StoredDocumentImage>> imagesCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).save(documentCaptor.capture(), parentCaptor.capture(), chunksCaptor.capture(), imagesCaptor.capture());
        assertThat(documentCaptor.getValue().imageCount()).isEqualTo(2);
        assertThat(documentCaptor.getValue().usefulImageCount()).isEqualTo(2);
        assertThat(imagesCaptor.getValue()).hasSize(2);
        assertThat(imagesCaptor.getValue())
                .extracting(StoredDocumentImage::processingStatus)
                .containsOnly("PROCESSED");
    }
}
