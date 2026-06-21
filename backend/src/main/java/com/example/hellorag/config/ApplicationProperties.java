package com.example.hellorag.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "app.rag")
public record ApplicationProperties(
        @Min(1) @Max(20) int topK,
        @Min(2) @Max(50) int maxHistoryMessages,
        ChunkingProperties chunking,
        HybridRetrievalProperties hybrid,
        RerankProperties rerank,
        MineruProperties mineru,
        ImageProcessingProperties images
) {
    public ApplicationProperties {
        if (chunking == null) {
            chunking = new ChunkingProperties(1400, 450, 100);
        }
        if (hybrid == null) {
            hybrid = new HybridRetrievalProperties(8, 8, 60);
        }
        if (rerank == null) {
            rerank = new RerankProperties(
                    true,
                    8,
                    "https://api.siliconflow.cn/v1",
                    "",
                    "Qwen/Qwen3-Reranker-8B",
                    "Please rerank the documents based on the query."
            );
        }
        if (mineru == null) {
            mineru = new MineruProperties(
                    "https://mineru.net/api/v1/agent",
                    Duration.ofMinutes(5),
                    Duration.ofSeconds(3),
                    "ch",
                    true,
                    false,
                    true,
                    "https://mineru.net/api/v4",
                    "",
                    "vlm",
                    10 * 1024 * 1024,
                    20,
                    200 * 1024 * 1024,
                    200,
                    new MineruProxyProperties(null, null)
            );
        }
        if (images == null) {
            images = new ImageProcessingProperties(
                    true,
                    0.6d,
                    20,
                    5,
                    true,
                    true,
                    3,
                    "https://api.siliconflow.cn/v1",
                    "",
                    "deepseek-ai/DeepSeek-OCR",
                    "Extract visible text and summarize the image for retrieval."
            );
        }
    }

    public record HybridRetrievalProperties(
            @Min(1) @Max(50) int vectorCandidateCount,
            @Min(1) @Max(50) int lexicalCandidateCount,
            @Min(1) @Max(200) int rrfK
    ) {
    }

    public record RerankProperties(
            boolean enabled,
            @Min(1) @Max(50) int candidateCount,
            @NotBlank String baseUrl,
            String apiKey,
            @NotBlank String model,
            @NotBlank String instruction
    ) {
        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record ChunkingProperties(
            @Min(400) @Max(8000) int parentChunkSize,
            @Min(120) @Max(2000) int childChunkSize,
            @Min(0) @Max(500) int childChunkOverlap
    ) {
        public ChunkingProperties {
            if (childChunkOverlap >= childChunkSize) {
                throw new IllegalArgumentException("app.rag.chunking.child-chunk-overlap must be smaller than child-chunk-size");
            }
        }
    }

    public record ImageProcessingProperties(
            boolean enabled,
            double selectionThreshold,
            @Min(0) @Max(200) int maxImagesPerDocument,
            @Min(0) @Max(50) int maxSelectedImagesPerDocument,
            boolean removeLowValueImages,
            boolean insertImageSummary,
            @Min(1) @Max(16) int maxConcurrentRequests,
            @NotBlank String baseUrl,
            String apiKey,
            @NotBlank String model,
            @NotBlank String prompt
    ) {
        public boolean configured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record MineruProperties(
            @NotBlank String baseUrl,
            Duration timeout,
            Duration pollInterval,
            @NotBlank String language,
            boolean enableTable,
            boolean ocr,
            boolean enableFormula,
            @NotBlank String preciseBaseUrl,
            String apiToken,
            @NotBlank String preciseModelVersion,
            @Min(1) long agentMaxFileSizeBytes,
            @Min(1) int agentMaxPages,
            @Min(1) long preciseMaxFileSizeBytes,
            @Min(1) int preciseMaxPages,
            MineruProxyProperties proxy
    ) {
        public MineruProperties {
            if (timeout == null) {
                timeout = Duration.ofMinutes(5);
            }
            if (pollInterval == null) {
                pollInterval = Duration.ofSeconds(3);
            }
            if (preciseBaseUrl == null || preciseBaseUrl.isBlank()) {
                preciseBaseUrl = "https://mineru.net/api/v4";
            }
            if (apiToken == null) {
                apiToken = "";
            }
            if (preciseModelVersion == null || preciseModelVersion.isBlank()) {
                preciseModelVersion = "vlm";
            }
            if (agentMaxFileSizeBytes <= 0) {
                agentMaxFileSizeBytes = 10 * 1024 * 1024;
            }
            if (agentMaxPages <= 0) {
                agentMaxPages = 20;
            }
            if (preciseMaxFileSizeBytes <= 0) {
                preciseMaxFileSizeBytes = 200 * 1024 * 1024;
            }
            if (preciseMaxPages <= 0) {
                preciseMaxPages = 200;
            }
            if (proxy == null) {
                proxy = new MineruProxyProperties(null, null);
            }
        }

        public boolean preciseApiEnabled() {
            return apiToken != null && !apiToken.isBlank();
        }
    }

    public record MineruProxyProperties(
            String host,
            Integer port
    ) {
        public boolean enabled() {
            return host != null && !host.isBlank() && port != null && port > 0;
        }
    }
}
