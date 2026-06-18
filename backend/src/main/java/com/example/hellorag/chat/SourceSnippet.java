package com.example.hellorag.chat;

public record SourceSnippet(
        String documentId,
        String chunkId,
        Integer chunkIndex,
        String title,
        String snippet,
        Double score
) {
}
