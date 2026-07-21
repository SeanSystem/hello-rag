package com.example.hellorag.document.api;

import com.example.hellorag.document.domain.StoredDocument;
import java.time.Instant;

public record DocumentListItem(
        String documentId,
        String filename,
        String markdownFilename,
        String mineruTaskId,
        String markdownUrl,
        int chunkCount,
        int imageCount,
        int usefulImageCount,
        String imageProcessingStatus,
        Instant createdAt
) {
    public static DocumentListItem from(StoredDocument document) {
        return new DocumentListItem(
                document.documentId(),
                document.filename(),
                document.markdownFilename(),
                document.mineruTaskId(),
                document.markdownUrl(),
                document.chunkCount(),
                document.imageCount(),
                document.usefulImageCount(),
                document.imageProcessingStatus(),
                document.createdAt()
        );
    }
}
