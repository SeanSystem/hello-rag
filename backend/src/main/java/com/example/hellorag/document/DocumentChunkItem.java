package com.example.hellorag.document;

public record DocumentChunkItem(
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
    public static DocumentChunkItem from(StoredDocumentChunk chunk) {
        return new DocumentChunkItem(
                chunk.id(),
                chunk.documentId(),
                chunk.parentId(),
                chunk.chunkIndex(),
                chunk.childIndex(),
                chunk.headingPath(),
                chunk.title(),
                chunk.content(),
                chunk.charCount(),
                chunk.startOffset(),
                chunk.endOffset()
        );
    }
}
