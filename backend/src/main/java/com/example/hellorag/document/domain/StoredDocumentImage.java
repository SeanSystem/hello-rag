package com.example.hellorag.document.domain;

import java.time.Instant;

public record StoredDocumentImage(
        String id,
        String documentId,
        int imageIndex,
        String sectionHeadingPath,
        String sectionTitle,
        String markdownImageText,
        String imagePath,
        String altText,
        String surroundingText,
        double candidateScore,
        boolean selected,
        String imageType,
        String ocrText,
        String imageSummary,
        String importanceReason,
        String processingStatus,
        Instant createdAt
) {
}
