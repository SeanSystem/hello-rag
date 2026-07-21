package com.example.hellorag.chat.retrieval;

import com.example.hellorag.chat.rerank.RerankService;
import com.example.hellorag.chat.retrieval.HybridChunkRetriever;
import com.example.hellorag.chat.retrieval.LexicalChunkSearchService;
import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.domain.StoredDocumentChunk;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.apache.logging.log4j.core.layout.AbstractStringLayout;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HybridChunkRetrieverTest {

    private static ApplicationProperties properties(boolean rerankEnabled) {
        return new ApplicationProperties(
                4,
                12,
                new ApplicationProperties.ChunkingProperties(1400, 450, 100),
                new ApplicationProperties.HybridRetrievalProperties(4, 4, 60),
                new ApplicationProperties.RerankProperties(
                        rerankEnabled,
                        4,
                        "https://api.siliconflow.cn/v1",
                        "test-key",
                        "Qwen/Qwen3-Reranker-8B",
                        "Please rerank the documents based on the query."
                ),
                null,
                null
        );
    }

    @Test
    void promotesChunkReturnedByBothVectorAndLexicalResultsUsingRrf() {
        VectorStore vectorStore = mock(VectorStore.class);
        LexicalChunkSearchService lexicalSearchService = mock(LexicalChunkSearchService.class);
        RerankService rerankService = mock(RerankService.class);
        ApplicationProperties properties = properties(false);
        HybridChunkRetriever retriever = new HybridChunkRetriever(vectorStore, lexicalSearchService, rerankService, properties);

        Document vectorShared = new Document("shared from vector", Map.of(
                "documentId", "doc-1",
                "parentId", "parent-1",
                "chunkId", "chunk-shared",
                "chunkIndex", 0,
                "childIndex", 0,
                "title", "Install",
                "headingPath", "Guide > Install"
        ));
        Document vectorOnly = new Document("vector only", Map.of(
                "documentId", "doc-1",
                "parentId", "parent-2",
                "chunkId", "chunk-vector",
                "chunkIndex", 1,
                "childIndex", 0,
                "title", "Usage",
                "headingPath", "Guide > Usage"
        ));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(vectorOnly, vectorShared));
        when(lexicalSearchService.search("install command", 4)).thenReturn(List.of(
                new LexicalChunkSearchService.ScoredChunk(
                        new com.example.hellorag.document.domain.StoredDocumentChunk(
                                "chunk-shared",
                                "doc-1",
                                "parent-1",
                                0,
                                0,
                                "Guide > Install",
                                "Install",
                                "shared from lexical",
                                19,
                                null,
                                null
                        ),
                        3.2
                )
        ));
        when(rerankService.rerank(any(), any(), any(Integer.class))).thenAnswer(invocation -> invocation.getArgument(1));

        List<Document> results = retriever.retrieve("install command");

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getMetadata().get("chunkId")).isEqualTo("chunk-shared");
        assertThat(results.get(0).getMetadata()).containsKey("score");
    }

    @Test
    void filtersNullMetadataValuesFromVectorMatchesBeforeRebuildingDocuments() {
        VectorStore vectorStore = mock(VectorStore.class);
        LexicalChunkSearchService lexicalSearchService = mock(LexicalChunkSearchService.class);
        RerankService rerankService = mock(RerankService.class);
        ApplicationProperties properties = properties(false);
        HybridChunkRetriever retriever = new HybridChunkRetriever(vectorStore, lexicalSearchService, rerankService, properties);

        Document vectorDocument = mock(Document.class);
        java.util.Map<String, Object> metadata = new java.util.HashMap<>();
        metadata.put("documentId", "doc-1");
        metadata.put("parentId", "parent-1");
        metadata.put("chunkId", "chunk-1");
        metadata.put("chunkIndex", 0);
        metadata.put("childIndex", null);
        metadata.put("headingPath", null);
        when(vectorDocument.getText()).thenReturn("vector match");
        when(vectorDocument.getMetadata()).thenReturn(metadata);
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(vectorDocument));
        when(lexicalSearchService.search("install", 4)).thenReturn(List.of());
        when(rerankService.rerank(any(), any(), any(Integer.class))).thenAnswer(invocation -> invocation.getArgument(1));

        List<Document> results = retriever.retrieve("install");

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getMetadata()).doesNotContainKeys("childIndex", "headingPath");
        assertThat(results.get(0).getMetadata()).containsKey("score");
    }

    @Test
    void usesRerankOrderWhenEnabled() {
        VectorStore vectorStore = mock(VectorStore.class);
        LexicalChunkSearchService lexicalSearchService = mock(LexicalChunkSearchService.class);
        RerankService rerankService = mock(RerankService.class);
        HybridChunkRetriever retriever = new HybridChunkRetriever(vectorStore, lexicalSearchService, rerankService, properties(true));

        Document first = new Document("first", Map.of(
                "documentId", "doc-1",
                "parentId", "parent-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "childIndex", 0,
                "title", "A",
                "headingPath", "Guide > A"
        ));
        Document second = new Document("second", Map.of(
                "documentId", "doc-1",
                "parentId", "parent-2",
                "chunkId", "chunk-2",
                "chunkIndex", 1,
                "childIndex", 0,
                "title", "B",
                "headingPath", "Guide > B"
        ));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(first, second));
        when(lexicalSearchService.search("query", 4)).thenReturn(List.of());
        when(rerankService.rerank(
                eq("query"),
                argThat(documents -> documents.size() == 2
                        && "chunk-1".equals(documents.get(0).getMetadata().get("chunkId"))
                        && "chunk-2".equals(documents.get(1).getMetadata().get("chunkId"))),
                eq(2)
        )).thenReturn(List.of(second, first));

        List<Document> results = retriever.retrieve("query");

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getMetadata().get("chunkId")).isEqualTo("chunk-2");
    }

    @Test
    void logsRetrievalPipelineStages() {
        VectorStore vectorStore = mock(VectorStore.class);
        LexicalChunkSearchService lexicalSearchService = mock(LexicalChunkSearchService.class);
        RerankService rerankService = mock(RerankService.class);
        HybridChunkRetriever retriever = new HybridChunkRetriever(vectorStore, lexicalSearchService, rerankService, properties(true));

        Document first = new Document("first", Map.of(
                "documentId", "doc-1",
                "parentId", "parent-1",
                "chunkId", "chunk-1",
                "chunkIndex", 0,
                "childIndex", 0,
                "title", "A",
                "headingPath", "Guide > A"
        ));
        when(vectorStore.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(first));
        when(lexicalSearchService.search("query", 4)).thenReturn(List.of());
        when(rerankService.rerank(any(), any(), any(Integer.class))).thenAnswer(invocation -> invocation.getArgument(1));

        TestAppender appender = attachAppender(HybridChunkRetriever.class);
        try {
            retriever.retrieve("query");
        } finally {
            detachAppender(HybridChunkRetriever.class, appender);
        }

        assertThat(appender.messages()).anyMatch(message -> message.contains("Vector retrieval completed"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Lexical retrieval completed"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("RRF fusion completed"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Rerank completed"));
        assertThat(appender.messages()).anyMatch(message -> message.contains("Hybrid retrieval completed"));
    }

    private TestAppender attachAppender(Class<?> target) {
        Logger logger = (Logger) LogManager.getLogger(target);
        TestAppender appender = new TestAppender(target.getSimpleName());
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private void detachAppender(Class<?> target, TestAppender appender) {
        Logger logger = (Logger) LogManager.getLogger(target);
        logger.removeAppender((Appender) appender);
        appender.stop();
    }

    private static final class TestAppender extends AbstractAppender {
        private final List<String> messages = new ArrayList<>();

        TestAppender(String name) {
            super(name, null, new PlainLayout(), false, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }

        List<String> messages() {
            return messages;
        }
    }

    private static final class PlainLayout extends AbstractStringLayout {
        protected PlainLayout() {
            super(StandardCharsets.UTF_8);
        }

        @Override
        public String toSerializable(LogEvent event) {
            return event.getMessage().getFormattedMessage();
        }
    }
}
