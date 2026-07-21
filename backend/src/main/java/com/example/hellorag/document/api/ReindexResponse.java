package com.example.hellorag.document.api;


public record ReindexResponse(
        int documents,
        int chunks
) {
}
