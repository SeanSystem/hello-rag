package com.example.hellorag.document;

public record DocumentChunkItem(
        String id,
        String documentId,
        int chunkIndex,
        String content,
        int charCount
) {
    public static DocumentChunkItem from(StoredDocumentChunk chunk) {
        return new DocumentChunkItem(
                chunk.id(),
                chunk.documentId(),
                chunk.chunkIndex(),
                chunk.content(),
                chunk.charCount()
        );
    }
}
