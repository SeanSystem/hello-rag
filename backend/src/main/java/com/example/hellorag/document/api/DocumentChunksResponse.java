package com.example.hellorag.document.api;

import java.util.List;

public record DocumentChunksResponse(
        DocumentListItem document,
        List<ParentChunkItem> parents,
        List<DocumentChunkItem> chunks,
        List<DocumentImageItem> images
) {
}
