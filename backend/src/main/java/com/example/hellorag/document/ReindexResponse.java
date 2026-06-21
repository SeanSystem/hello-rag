package com.example.hellorag.document;

public record ReindexResponse(
        int documents,
        int chunks
) {
}
