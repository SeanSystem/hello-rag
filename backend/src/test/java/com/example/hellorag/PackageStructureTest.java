package com.example.hellorag;

import com.example.hellorag.chat.application.ChatService;
import com.example.hellorag.chat.rerank.RerankService;
import com.example.hellorag.chat.retrieval.HybridChunkRetriever;
import com.example.hellorag.common.error.GlobalExceptionHandler;
import com.example.hellorag.document.api.DocumentController;
import com.example.hellorag.document.application.DocumentIngestionService;
import com.example.hellorag.document.image.DocumentImageUnderstandingService;
import com.example.hellorag.document.integration.mineru.MineruMarkdownClient;
import com.example.hellorag.document.repository.DocumentChunkRepository;
import com.example.hellorag.embedding.provider.OpenAiCompatibleEmbeddingModel;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class PackageStructureTest {

    @Test
    void representativeBackendClassesLiveInResponsibilityPackages() {
        assertClassExists("com.example.hellorag.document.api.DocumentController");
        assertClassExists("com.example.hellorag.document.application.DocumentIngestionService");
        assertClassExists("com.example.hellorag.document.repository.DocumentChunkRepository");
        assertClassExists("com.example.hellorag.document.integration.mineru.MineruMarkdownClient");
        assertClassExists("com.example.hellorag.document.image.DocumentImageUnderstandingService");
        assertClassExists("com.example.hellorag.chat.application.ChatService");
        assertClassExists("com.example.hellorag.chat.retrieval.HybridChunkRetriever");
        assertClassExists("com.example.hellorag.chat.rerank.RerankService");
        assertClassExists("com.example.hellorag.embedding.provider.OpenAiCompatibleEmbeddingModel");
        assertClassExists("com.example.hellorag.common.error.GlobalExceptionHandler");
    }

    private void assertClassExists(String className) {
        assertDoesNotThrow(() -> Class.forName(className), className);
    }
}
