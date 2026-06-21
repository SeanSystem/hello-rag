package com.example.hellorag.document;

import java.util.List;

public record MarkdownEnrichmentResult(
        String cleanedMarkdown,
        List<MarkdownImageReference> selectedImages,
        List<MarkdownImageReference> filteredOutImages
) {
}
