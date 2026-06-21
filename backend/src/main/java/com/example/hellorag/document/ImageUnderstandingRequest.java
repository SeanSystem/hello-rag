package com.example.hellorag.document;

public record ImageUnderstandingRequest(
        String documentId,
        String imagePath,
        String altText,
        String headingPath,
        String sectionTitle,
        String surroundingText,
        String mimeType,
        byte[] bytes
) {
}
