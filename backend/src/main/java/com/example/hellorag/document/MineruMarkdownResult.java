package com.example.hellorag.document;

public record MineruMarkdownResult(
        String taskId,
        String markdownUrl,
        String markdown,
        java.util.Map<String, byte[]> imageAssets
) {
}
