package com.example.hellorag.document;

public record StoredDocumentChunk(
        String id,
        String documentId,
        int chunkIndex,
        String content,
        int charCount
) {
}
