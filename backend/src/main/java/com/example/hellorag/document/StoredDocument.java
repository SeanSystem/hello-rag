package com.example.hellorag.document;

import java.time.Instant;

public record StoredDocument(
        String documentId,
        String filename,
        String markdownFilename,
        String mineruTaskId,
        String markdownUrl,
        int chunkCount,
        Instant createdAt
) {
}
