package com.example.hellorag.document.domain;

import java.time.Instant;

public record StoredDocument(
        String documentId,
        String filename,
        String markdownFilename,
        String mineruTaskId,
        String markdownUrl,
        String rawMarkdown,
        String cleanedMarkdown,
        int chunkCount,
        int imageCount,
        int usefulImageCount,
        String imageProcessingStatus,
        Instant createdAt
) {
}
