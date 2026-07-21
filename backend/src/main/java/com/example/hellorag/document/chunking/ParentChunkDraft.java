package com.example.hellorag.document.chunking;


public record ParentChunkDraft(
        int parentIndex,
        String headingPath,
        String title,
        String content
) {
}
