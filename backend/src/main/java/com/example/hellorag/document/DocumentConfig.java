package com.example.hellorag.document;

import com.example.hellorag.config.ApplicationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DocumentConfig {

    @Bean
    MarkdownChunker markdownChunker(ApplicationProperties properties) {
        return new MarkdownChunker(
                properties.chunking().parentChunkSize(),
                properties.chunking().childChunkSize(),
                properties.chunking().childChunkOverlap()
        );
    }
}
