package com.example.hellorag.document.config;

import com.example.hellorag.config.ApplicationProperties;
import com.example.hellorag.document.chunking.MarkdownChunker;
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
