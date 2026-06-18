package com.example.hellorag.chat;

public record SourceSnippet(
        String documentId,
        String title,
        String snippet,
        Double score
) {
}

