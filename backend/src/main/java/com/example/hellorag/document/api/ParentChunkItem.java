package com.example.hellorag.document.api;

import com.example.hellorag.document.domain.StoredParentDocumentChunk;

public record ParentChunkItem(
        String id,
        String documentId,
        int parentIndex,
        String headingPath,
        String title,
        String content,
        int charCount,
        int childCount
) {
    public static ParentChunkItem from(StoredParentDocumentChunk chunk) {
        return new ParentChunkItem(
                chunk.id(),
                chunk.documentId(),
                chunk.parentIndex(),
                chunk.headingPath(),
                chunk.title(),
                chunk.content(),
                chunk.charCount(),
                chunk.childCount()
        );
    }
}
