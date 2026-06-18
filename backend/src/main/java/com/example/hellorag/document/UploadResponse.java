package com.example.hellorag.document;

public record UploadResponse(
        String documentId,
        String filename,
        int chunks
) {
}

