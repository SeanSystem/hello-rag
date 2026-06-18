package com.example.hellorag.document;

public record UploadResponse(
        String documentId,
        String filename,
        String markdownFilename,
        String mineruTaskId,
        int chunks
) {
}
