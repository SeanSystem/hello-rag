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
        @Min(200) @Max(4000) int chunkSize,
        @Min(0) @Max(1000) int chunkOverlap,
        MineruProperties mineru
) {
    public ApplicationProperties {
        if (mineru == null) {
            mineru = new MineruProperties(
                    "https://mineru.net/api/v1/agent",
                    Duration.ofMinutes(5),
                    Duration.ofSeconds(3),
                    "ch",
                    true,
                    false,
                    true,
                    new MineruProxyProperties(null, null)
            );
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
            MineruProxyProperties proxy
    ) {
        public MineruProperties {
            if (timeout == null) {
                timeout = Duration.ofMinutes(5);
            }
            if (pollInterval == null) {
                pollInterval = Duration.ofSeconds(3);
            }
            if (proxy == null) {
                proxy = new MineruProxyProperties(null, null);
            }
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
