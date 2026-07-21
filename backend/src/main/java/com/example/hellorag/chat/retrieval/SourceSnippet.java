package com.example.hellorag.chat.retrieval;


public record SourceSnippet(
        String documentId,
        String parentId,
        String chunkId,
        Integer parentIndex,
        Integer chunkIndex,
        Integer childIndex,
        String title,
        String headingPath,
        String snippet,
        Double score
) {
}
