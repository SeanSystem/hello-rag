package com.example.hellorag.document;

import java.util.List;

public record DocumentChunksResponse(
        DocumentListItem document,
        List<DocumentChunkItem> chunks
) {
}
