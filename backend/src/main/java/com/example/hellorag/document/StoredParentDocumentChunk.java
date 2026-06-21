package com.example.hellorag.document;

public record StoredParentDocumentChunk(
        String id,
        String documentId,
        int parentIndex,
        String headingPath,
        String title,
        String content,
        int charCount,
        int childCount
) {
}
