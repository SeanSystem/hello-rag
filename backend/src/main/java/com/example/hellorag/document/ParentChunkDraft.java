package com.example.hellorag.document;

public record ParentChunkDraft(
        int parentIndex,
        String headingPath,
        String title,
        String content
) {
}
