package com.example.hellorag.document;

public record ChildChunkDraft(
        int chunkIndex,
        int parentIndex,
        int childIndex,
        String headingPath,
        String title,
        String content,
        Integer startOffset,
        Integer endOffset
) {
}
