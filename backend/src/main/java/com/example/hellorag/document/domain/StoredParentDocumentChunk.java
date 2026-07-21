package com.example.hellorag.document.domain;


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
