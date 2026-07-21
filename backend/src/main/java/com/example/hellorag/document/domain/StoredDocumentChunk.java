package com.example.hellorag.document.domain;


public record StoredDocumentChunk(
        String id,
        String documentId,
        String parentId,
        int chunkIndex,
        int childIndex,
        String headingPath,
        String title,
        String content,
        int charCount,
        Integer startOffset,
        Integer endOffset
) {
}
